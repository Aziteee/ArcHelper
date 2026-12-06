package com.archelper.app.st3

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit

sealed class St3ExtractResult {
    data class Success(val snapshotFile: File, val bytes: Long) : St3ExtractResult()
    data class Failure(val title: String, val detail: String) : St3ExtractResult()
}

data class RootCheckResult(
    val available: Boolean,
    val identity: String,
    val detail: String
)

object RootSt3Extractor {

    private const val SNAPSHOT_NAME = "st3_snapshot.db"
    private const val TMP_NAME = "st3_snapshot.db.tmp"
    private val SQLITE_MAGIC = "SQLite format 3\u0000".toByteArray(StandardCharsets.US_ASCII)
    private val PACKAGE_REGEX = Regex("^[a-zA-Z0-9_.]+$")

    fun snapshotFile(context: Context): File = File(context.filesDir, SNAPSHOT_NAME)

    suspend fun checkRootAvailable(): RootCheckResult = withContext(Dispatchers.IO) {
        try {
            val attempts = listOf(
                listOf("su", "--mount-master", "-c", "id"),
                listOf("su", "-mm", "-c", "id"),
                listOf("su", "-c", "id")
            )
            var lastOut = ""
            var lastErr = ""
            var lastExit = -1
            for ((index, cmd) in attempts.withIndex()) {
                val res = execSuText(cmd)
                lastOut = res.stdout
                lastErr = res.stderr
                lastExit = res.exitCode
                if (res.finished && res.exitCode == 0 && res.stdout.contains("uid=0")) {
                    return@withContext RootCheckResult(
                        true,
                        res.stdout,
                        "已获取 Root 权限（只读流式提取，不会修改游戏目录）"
                    )
                }
                if (index < attempts.lastIndex && isUnsupportedFlagError(res.stderr)) {
                    continue
                }
                break
            }
            val hint = when {
                lastErr.contains("Permission denied", ignoreCase = true) ||
                    lastErr.contains("denied", ignoreCase = true) ->
                    "Root 权限被拒绝，请在 KernelSU / Magisk 管理器中为 ArcHelper 授权超级用户权限。"
                lastErr.isNotEmpty() -> lastErr
                else -> "未检测到 uid=0 权限（exit=$lastExit）。"
            }
            RootCheckResult(false, lastOut, hint)
        } catch (e: IOException) {
            RootCheckResult(
                false,
                "",
                "未检测到 su 命令（如使用 KernelSU，请先在 KernelSU 管理器中为 ArcHelper 启用“超级用户”授权，未授权前系统会隐藏 su）：${e.message}"
            )
        } catch (e: Exception) {
            RootCheckResult(false, "", "检测 Root 失败：${e.message}")
        }
    }

    /**
     * Zero-trace extraction:
     * Streams Arcaea's `st3` via `su --mount-master -c` (global mount namespace to bypass
     * Android App Data Isolation) directly over stdout into ArcHelper's private `filesDir`.
     * No temporary files are created in Arcaea's folder, `/sdcard`, or `/data/local/tmp`,
     * and no file attributes/permissions are modified.
     */
    suspend fun extractFromRoot(
        context: Context,
        arcaeaPackage: String
    ): St3ExtractResult = withContext(Dispatchers.IO) {
        val pkg = arcaeaPackage.trim()
        if (!PACKAGE_REGEX.matches(pkg)) {
            return@withContext St3ExtractResult.Failure(
                title = "包名格式无效",
                detail = "非法的包名：$pkg"
            )
        }

        val sourcePath = "/data/data/$pkg/files/st3"
        val shellCmd = """
            if [ -f /data/data/$pkg/files/st3 ]; then
              cat /data/data/$pkg/files/st3
            elif [ -f /data/user/0/$pkg/files/st3 ]; then
              cat /data/user/0/$pkg/files/st3
            elif [ -f /data_mirror/data_ce/null/0/$pkg/files/st3 ]; then
              cat /data_mirror/data_ce/null/0/$pkg/files/st3
            else
              echo "No such file: /data/data/$pkg/files/st3" >&2
              exit 2
            fi
        """.trimIndent()

        val tmpFile = File(context.filesDir, TMP_NAME)
        val targetFile = snapshotFile(context)

        val flagVariants = listOf(
            listOf("su", "--mount-master", "-c", shellCmd),
            listOf("su", "-mm", "-c", shellCmd),
            listOf("su", "-c", shellCmd)
        )

        try {
            var finalResult: St3ExtractResult? = null
            for ((index, cmd) in flagVariants.withIndex()) {
                if (tmpFile.exists()) tmpFile.delete()
                val attempt = execSuToFile(cmd, tmpFile)
                if (!attempt.finished) {
                    tmpFile.delete()
                    return@withContext St3ExtractResult.Failure(
                        title = "Root 读取超时",
                        detail = "执行 su 读取 $sourcePath 超时，请检查 Root 授权弹窗是否等待确认。"
                    )
                }

                if (attempt.exitCode == 0 && attempt.bytes >= SQLITE_MAGIC.size && isValidSqliteFile(tmpFile)) {
                    if (targetFile.exists()) targetFile.delete()
                    if (!tmpFile.renameTo(targetFile)) {
                        tmpFile.copyTo(targetFile, overwrite = true)
                        tmpFile.delete()
                    }
                    return@withContext St3ExtractResult.Success(targetFile, targetFile.length())
                }

                if (index < flagVariants.lastIndex && isUnsupportedFlagError(attempt.stderr)) {
                    continue
                }

                tmpFile.delete()
                finalResult = if (attempt.exitCode != 0) {
                    val stderrText = attempt.stderr
                    val detail = when {
                        stderrText.contains("No such file", ignoreCase = true) ->
                            "未找到存档文件：$sourcePath（请确认已安装 Arcaea 并至少运行一次生成本地存档）。"
                        stderrText.contains("Permission denied", ignoreCase = true) ||
                            stderrText.contains("not allowed", ignoreCase = true) ||
                            stderrText.isEmpty() ->
                            "Root 授权被拒绝或未开启。请在 KernelSU / Magisk 中允许 ArcHelper 使用超级用户权限。\n$stderrText".trim()
                        else -> "su 返回错误码 ${attempt.exitCode}：$stderrText"
                    }
                    St3ExtractResult.Failure("无法通过 Root 读取 ST3", detail)
                } else {
                    St3ExtractResult.Failure(
                        title = "ST3 文件校验失败",
                        detail = "读取到 ${attempt.bytes} 字节，但不是有效的 SQLite 3 数据库（${attempt.stderr}）。"
                    )
                }
                break
            }

            finalResult ?: St3ExtractResult.Failure("读取 ST3 失败", "未知错误")
        } catch (e: IOException) {
            tmpFile.delete()
            St3ExtractResult.Failure(
                title = "无法执行 su",
                detail = "未找到 su 命令或执行失败（如设备使用 KernelSU，请先在 KernelSU 管理器中为 ArcHelper 开启“超级用户”权限；未授权前 KernelSU 会向应用隐藏 su）。\n${e.message}\n你也可以使用「导入 ST3」手动选择本地存档。"
            )
        } catch (e: Exception) {
            tmpFile.delete()
            St3ExtractResult.Failure(
                title = "读取 ST3 失败",
                detail = e.message ?: e.javaClass.simpleName
            )
        }
    }

    private data class SuTextOutput(val finished: Boolean, val exitCode: Int, val stdout: String, val stderr: String)
    private data class SuFileOutput(val finished: Boolean, val exitCode: Int, val bytes: Long, val stderr: String)

    private fun isUnsupportedFlagError(stderr: String): Boolean {
        return stderr.contains("Unknown option", ignoreCase = true) ||
            stderr.contains("invalid option", ignoreCase = true) ||
            stderr.contains("unrecognized option", ignoreCase = true) ||
            stderr.contains("Usage:", ignoreCase = true)
    }

    private fun execSuText(cmd: List<String>): SuTextOutput {
        val process = ProcessBuilder(cmd).redirectErrorStream(false).start()
        return try {
            val stdout = StringBuilder()
            val stderr = StringBuilder()
            val errThread = Thread {
                runCatching {
                    process.errorStream.bufferedReader(StandardCharsets.UTF_8).use { stderr.append(it.readText()) }
                }
            }.apply { start() }
            process.inputStream.bufferedReader(StandardCharsets.UTF_8).use { stdout.append(it.readText()) }
            val finished = process.waitFor(8, TimeUnit.SECONDS)
            if (!finished) process.destroyForcibly()
            errThread.join(1000)
            SuTextOutput(
                finished = finished,
                exitCode = if (finished) process.exitValue() else -1,
                stdout = stdout.toString().trim(),
                stderr = stderr.toString().trim()
            )
        } finally {
            runCatching { process.destroy() }
        }
    }

    private fun execSuToFile(cmd: List<String>, outFile: File): SuFileOutput {
        val process = ProcessBuilder(cmd).redirectErrorStream(false).start()
        return try {
            val errBuf = StringBuilder()
            val errThread = Thread {
                runCatching {
                    process.errorStream.bufferedReader(StandardCharsets.UTF_8).use { reader ->
                        errBuf.append(reader.readText())
                    }
                }
            }.apply { start() }

            var totalBytes = 0L
            process.inputStream.use { input ->
                outFile.outputStream().use { out ->
                    val buffer = ByteArray(8192)
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        out.write(buffer, 0, read)
                        totalBytes += read
                    }
                    out.flush()
                }
            }

            val finished = process.waitFor(15, TimeUnit.SECONDS)
            if (!finished) process.destroyForcibly()
            errThread.join(1500)

            SuFileOutput(
                finished = finished,
                exitCode = if (finished) process.exitValue() else -1,
                bytes = totalBytes,
                stderr = errBuf.toString().trim()
            )
        } finally {
            runCatching { process.destroy() }
        }
    }

    suspend fun importFromUri(context: Context, uri: Uri): St3ExtractResult =
        withContext(Dispatchers.IO) {
            val tmpFile = File(context.filesDir, TMP_NAME)
            val targetFile = snapshotFile(context)
            if (tmpFile.exists()) tmpFile.delete()
            try {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    tmpFile.outputStream().use { out ->
                        input.copyTo(out)
                        out.flush()
                    }
                } ?: return@withContext St3ExtractResult.Failure(
                    title = "无法打开文件",
                    detail = "ContentResolver 无法读取所选 URI：$uri"
                )

                if (!isValidSqliteFile(tmpFile)) {
                    tmpFile.delete()
                    return@withContext St3ExtractResult.Failure(
                        title = "文件格式无效",
                        detail = "所选文件不是有效的 Arcaea ST3 (SQLite 3) 存档文件。"
                    )
                }

                if (targetFile.exists()) targetFile.delete()
                if (!tmpFile.renameTo(targetFile)) {
                    tmpFile.copyTo(targetFile, overwrite = true)
                    tmpFile.delete()
                }
                St3ExtractResult.Success(targetFile, targetFile.length())
            } catch (e: Exception) {
                tmpFile.delete()
                St3ExtractResult.Failure("导入 ST3 失败", e.message ?: e.javaClass.simpleName)
            }
        }

    fun isValidSqliteFile(file: File): Boolean {
        if (!file.exists() || file.length() < SQLITE_MAGIC.size) return false
        val header = ByteArray(SQLITE_MAGIC.size)
        file.inputStream().use { input ->
            val read = input.read(header)
            if (read != SQLITE_MAGIC.size) return false
        }
        return header.contentEquals(SQLITE_MAGIC)
    }
}
