package com.archelper.app.ui

import android.app.Application
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.archelper.app.core.completion.CompletionCalculator
import com.archelper.app.core.data.ChartRepository
import com.archelper.app.core.data.HistoryStore
import com.archelper.app.core.data.LocalScoreOverrideStore
import com.archelper.app.core.data.SettingsStore
import com.archelper.app.core.data.ThemeMode
import com.archelper.app.core.model.B50Impact
import com.archelper.app.core.model.B50Report
import com.archelper.app.core.model.ChartRecord
import com.archelper.app.core.model.ClearStatus
import com.archelper.app.core.model.CompletionReport
import com.archelper.app.core.model.CompletionSortMode
import com.archelper.app.core.model.HistorySource
import com.archelper.app.core.model.LocalScoreRecord
import com.archelper.app.core.model.OcrAnalysisResult
import com.archelper.app.core.model.PttHistoryRecord
import com.archelper.app.core.model.RawScoreRow
import com.archelper.app.core.model.ScoreHistoryRecord
import com.archelper.app.core.ptt.PttCalculator
import com.archelper.app.ocr.ArcaeaOcrParser
import com.archelper.app.ocr.DeepSeekOcrClient
import com.archelper.app.ocr.SongMatcher
import com.archelper.app.st3.B50ImageExporter
import com.archelper.app.st3.CompletionImageExporter
import com.archelper.app.st3.ExportedB50Image
import com.archelper.app.st3.RootSt3Extractor
import com.archelper.app.st3.St3DatabaseReader
import com.archelper.app.st3.St3ExtractResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

enum class MainTab(val title: String) {
    B50("B50 报告"),
    COMPLETION("完成表"),
    OCR("截图算分"),
    SETTINGS("设置")
}

enum class B50Filter(val label: String) {
    BEST50("Best 50"),
    OVERFLOW("溢出 B51-60"),
    ALL("全部成绩")
}

data class B50UiState(
    val isLoading: Boolean = false,
    val isExporting: Boolean = false,
    val report: B50Report? = null,
    val pttHistory: List<PttHistoryRecord> = emptyList(),
    val pttHistoryExpanded: Boolean = true,
    val filter: B50Filter = B50Filter.BEST50,
    val searchQuery: String = "",
    val statusMessage: String? = null,
    val errorTitle: String? = null,
    val errorDetail: String? = null,
    val lastImportedAt: Long = 0L,
    val lastExport: ExportedB50Image? = null
)

data class OcrUiState(
    val isProcessing: Boolean = false,
    val cachedImagePath: String? = null,
    val result: OcrAnalysisResult? = null,
    val errorMessage: String? = null
)

data class CompletionUiState(
    val isExporting: Boolean = false,
    val report: CompletionReport? = null,
    val upperTenths: Int = CompletionCalculator.DEFAULT_UPPER_TENTHS,
    val lowerTenths: Int = CompletionCalculator.DEFAULT_LOWER_TENTHS,
    val hideUnplayed: Boolean = false,
    val difficultyFilter: String? = null,
    val sortMode: CompletionSortMode = CompletionSortMode.SCORE_DESC,
    val searchQuery: String = "",
    val collapsedConstants: Set<Int> = emptySet(),
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

data class SettingsUiState(
    val deepSeekApiKey: String = "",
    val arcaeaPackage: String = SettingsStore.DEFAULT_ARCAEA_PKG,
    val autoReadSt3OnLaunch: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColorEnabled: Boolean = true,
    val chartDbVersion: String = "",
    val chartDbUpdatedAt: String = "",
    val chartCount: Int = 0,
    val localOverrideCount: Int = 0,
    val pttHistoryCount: Int = 0,
    val scoreHistoryCount: Int = 0,
    val trackedChartCount: Int = 0,
    val isUpdatingDb: Boolean = false,
    val message: String? = null
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val ctx = application.applicationContext
    private val settings = SettingsStore(ctx)
    private val chartRepo = ChartRepository(ctx)
    private val localOverrides = LocalScoreOverrideStore(ctx)
    private val historyStore = HistoryStore(ctx)
    private val ocrClient = DeepSeekOcrClient()

    @Volatile
    private var latestSt3Rows: List<RawScoreRow> = emptyList()

    private val _activeTab = MutableStateFlow(MainTab.B50)
    val activeTab: StateFlow<MainTab> = _activeTab.asStateFlow()

    private val _b50State = MutableStateFlow(
        B50UiState(
            pttHistoryExpanded = settings.pttHistoryExpanded,
            lastImportedAt = settings.lastSt3ImportMillis
        )
    )
    val b50State: StateFlow<B50UiState> = _b50State.asStateFlow()

    private val _scoreHistories = MutableStateFlow<Map<String, List<ScoreHistoryRecord>>>(emptyMap())
    val scoreHistories: StateFlow<Map<String, List<ScoreHistoryRecord>>> = _scoreHistories.asStateFlow()

    private val _completionState = MutableStateFlow(
        CompletionUiState(
            upperTenths = settings.completionUpperTenths,
            lowerTenths = settings.completionLowerTenths,
            hideUnplayed = settings.completionHideUnplayed
        )
    )
    val completionState: StateFlow<CompletionUiState> = _completionState.asStateFlow()

    private val _ocrState = MutableStateFlow(OcrUiState())
    val ocrState: StateFlow<OcrUiState> = _ocrState.asStateFlow()

    private val _settingsState = MutableStateFlow(
        SettingsUiState(
            deepSeekApiKey = settings.deepSeekApiKey,
            arcaeaPackage = settings.arcaeaPackage,
            autoReadSt3OnLaunch = settings.autoReadSt3OnLaunch,
            themeMode = settings.themeMode,
            dynamicColorEnabled = settings.dynamicColorEnabled
        )
    )
    val settingsState: StateFlow<SettingsUiState> = _settingsState.asStateFlow()

    init {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                chartRepo.ensureLoaded()
            }
            val initialPttHistory = withContext(Dispatchers.IO) { historyStore.getPttHistory() }
            val initialScoreHistories = withContext(Dispatchers.IO) { historyStore.getAllChartHistories() }
            _b50State.update { it.copy(pttHistory = initialPttHistory) }
            _scoreHistories.value = initialScoreHistories
            _settingsState.update {
                it.copy(
                    chartDbVersion = chartRepo.version(),
                    chartDbUpdatedAt = chartRepo.updatedAt(),
                    chartCount = chartRepo.allCharts().size,
                    localOverrideCount = localOverrides.count(),
                    pttHistoryCount = initialPttHistory.size,
                    scoreHistoryCount = initialScoreHistories.values.sumOf { list -> list.size },
                    trackedChartCount = initialScoreHistories.count { (_, list) -> list.isNotEmpty() }
                )
            }
            // Auto-load previously extracted local snapshot if present before building fallback reports
            val cachedSnap = RootSt3Extractor.snapshotFile(ctx)
            val autoReadOnLaunch = settings.autoReadSt3OnLaunch
            if (cachedSnap.exists() && RootSt3Extractor.isValidSqliteFile(cachedSnap)) {
                loadSnapshot(
                    dbFile = cachedSnap,
                    statusPrefix = "已加载本地缓存 ST3 存档",
                    isExplicitImport = false,
                    historySource = HistorySource.INITIAL,
                    historyNote = "初始存档",
                    emitStatusMessage = !autoReadOnLaunch
                )
            } else if (localOverrides.count() > 0) {
                rebuildReportsFromCurrentRows()
            } else {
                rebuildCompletionReport()
            }

            if (autoReadOnLaunch) {
                performRootSt3Extract(
                    statusPrefixBuilder = { bytes -> "已自动通过 Root 读取 ST3 (${bytes / 1024} KB)" },
                    historyNote = "启动自动读取 ST3"
                )
            }
        }
    }

    fun selectTab(tab: MainTab) {
        _activeTab.value = tab
    }

    fun setB50Filter(filter: B50Filter) {
        _b50State.update { it.copy(filter = filter) }
    }

    fun togglePttHistoryExpanded() {
        val next = !_b50State.value.pttHistoryExpanded
        settings.pttHistoryExpanded = next
        _b50State.update { it.copy(pttHistoryExpanded = next) }
    }

    fun setB50Search(query: String) {
        _b50State.update { it.copy(searchQuery = query) }
    }

    fun clearB50Messages() {
        _b50State.update { it.copy(statusMessage = null, errorTitle = null, errorDetail = null) }
    }

    fun clearB50StatusMessage() {
        _b50State.update { it.copy(statusMessage = null) }
    }

    fun setCompletionRange(upperTenths: Int, lowerTenths: Int) {
        val normUpper = maxOf(upperTenths, lowerTenths)
        val normLower = minOf(upperTenths, lowerTenths)
        settings.completionUpperTenths = normUpper
        settings.completionLowerTenths = normLower
        _completionState.update {
            it.copy(upperTenths = normUpper, lowerTenths = normLower)
        }
        rebuildCompletionReport()
    }

    fun toggleCompletionHideUnplayed() {
        val next = !_completionState.value.hideUnplayed
        settings.completionHideUnplayed = next
        _completionState.update { it.copy(hideUnplayed = next) }
        rebuildCompletionReport()
    }

    fun setCompletionDifficultyFilter(diff: String?) {
        _completionState.update { it.copy(difficultyFilter = diff) }
        rebuildCompletionReport()
    }

    fun setCompletionSortMode(mode: CompletionSortMode) {
        _completionState.update { it.copy(sortMode = mode) }
        rebuildCompletionReport()
    }

    fun setCompletionSearch(query: String) {
        _completionState.update { it.copy(searchQuery = query) }
        rebuildCompletionReport()
    }

    fun toggleCompletionSectionCollapsed(constantTenths: Int) {
        _completionState.update { st ->
            val updated = st.collapsedConstants.toMutableSet()
            if (!updated.add(constantTenths)) {
                updated.remove(constantTenths)
            }
            st.copy(collapsedConstants = updated)
        }
    }

    fun setAllCompletionSectionsCollapsed(collapsed: Boolean) {
        _completionState.update { st ->
            val newSet = if (collapsed) {
                st.report?.sections?.map { it.constantTenths }?.toSet().orEmpty()
            } else {
                emptySet()
            }
            st.copy(collapsedConstants = newSet)
        }
    }

    fun clearCompletionMessages() {
        _completionState.update { it.copy(statusMessage = null, errorMessage = null) }
    }

    fun clearCompletionStatusMessage() {
        _completionState.update { it.copy(statusMessage = null) }
    }

    fun simulateChartTargetImpact(
        chart: ChartRecord,
        targetScore: Int,
        isClear: Boolean = true
    ): B50Impact? {
        val ptt = PttCalculator.calculatePlayPotential(targetScore, chart.constant, isClear = isClear)
        return PttCalculator.simulateB50Impact(_b50State.value.report, chart, ptt, targetScore)
    }

    fun saveLocalScoreOverride(
        chart: ChartRecord,
        score: Int,
        clearStatus: ClearStatus,
        perfect: Int,
        shinyPerfect: Int,
        far: Int,
        lost: Int
    ) {
        val clampedScore = score.coerceIn(0, 10_050_000)
        val st3Existing = latestSt3Rows
            .filter { it.songId == chart.songId && it.songDifficulty == chart.ratingClass }
            .maxOfOrNull { it.score }

        val cleanPure = perfect.coerceAtLeast(0)
        val cleanShiny = shinyPerfect.coerceIn(0, cleanPure)
        val record = LocalScoreRecord(
            songId = chart.songId,
            ratingClass = chart.ratingClass,
            score = clampedScore,
            perfect = cleanPure,
            shinyPerfect = cleanShiny,
            far = far.coerceAtLeast(0),
            lost = lost.coerceAtLeast(0),
            clearType = clearStatus.ordinal,
            updatedAtMillis = System.currentTimeMillis()
        )
        localOverrides.upsert(record)
        val shouldRecordChartHistory = st3Existing == null || clampedScore >= st3Existing
        if (shouldRecordChartHistory) {
            historyStore.recordChartScore(
                chart = chart,
                score = clampedScore,
                clearStatus = clearStatus,
                perfect = cleanPure,
                shinyPerfect = cleanShiny,
                far = far.coerceAtLeast(0),
                lost = lost.coerceAtLeast(0),
                source = HistorySource.LOCAL_EDIT,
                updateInPlaceIfSameScore = true
            )
        }
        val msg = if (st3Existing != null && st3Existing > clampedScore) {
            "当前 ST3 已有更高成绩 (${PttCalculator.formatScore(st3Existing)})，已沿用更高成绩"
        } else {
            "已保存「${chart.displayTitle}」本地成绩"
        }
        rebuildReportsFromCurrentRows(
            statusMessage = msg,
            pttHistorySource = HistorySource.LOCAL_EDIT,
            pttHistoryNote = "更新「${chart.displayTitle}」"
        )
    }

    fun deleteLocalScoreOverride(chart: ChartRecord) {
        localOverrides.remove(chart.key)
        rebuildReportsFromCurrentRows(statusMessage = "已恢复/删除「${chart.displayTitle}」本地记录")
    }

    fun clearAllLocalScoreOverrides() {
        localOverrides.clearAll()
        rebuildReportsFromCurrentRows(settingsMessage = "已清空全部本地分数记录")
    }

    fun snapshotCurrentPtt(note: String = "") {
        val report = _b50State.value.report ?: return
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                historyStore.recordPttSnapshot(
                    report = report,
                    source = HistorySource.MANUAL,
                    note = note,
                    force = true
                )
            }
            refreshHistoryStates(b50StatusMessage = "已记录当前 PTT 快照 (${report.formattedPotential})")
        }
    }

    fun addManualPttRecord(ptt: Double, note: String = "") {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                historyStore.addManualPttRecord(overallPotential = ptt, note = note)
            }
            refreshHistoryStates(b50StatusMessage = "已添加 PTT 历史记录 (${PttCalculator.floorTruncate(ptt, 3)})")
        }
    }

    fun deletePttHistoryRecord(id: String) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                historyStore.deletePttRecord(id)
            }
            refreshHistoryStates(b50StatusMessage = "已删除 PTT 历史记录")
        }
    }

    fun clearPttHistory() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                historyStore.clearPttHistory()
            }
            refreshHistoryStates(
                b50StatusMessage = "已清空 PTT 历史记录",
                settingsMessage = "已清空 PTT 历史记录"
            )
        }
    }

    fun deleteChartScoreHistory(chartKey: String, recordId: String) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                historyStore.deleteChartScoreRecord(chartKey, recordId)
            }
            refreshHistoryStates(b50StatusMessage = "已删除该条分数历史")
        }
    }

    fun clearAllScoreHistory() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                historyStore.clearAllScoreHistory()
            }
            refreshHistoryStates(settingsMessage = "已清空全部单曲分数历史")
        }
    }

    private fun refreshHistoryStates(
        b50StatusMessage: String? = null,
        settingsMessage: String? = null
    ) {
        val pttHist = historyStore.getPttHistory()
        val scoreHist = historyStore.getAllChartHistories()
        _b50State.update {
            it.copy(
                pttHistory = pttHist,
                statusMessage = b50StatusMessage ?: it.statusMessage
            )
        }
        _scoreHistories.value = scoreHist
        _settingsState.update {
            it.copy(
                pttHistoryCount = pttHist.size,
                scoreHistoryCount = scoreHist.values.sumOf { list -> list.size },
                trackedChartCount = scoreHist.count { (_, list) -> list.isNotEmpty() },
                message = settingsMessage ?: it.message
            )
        }
    }

    private fun rebuildReportsFromCurrentRows(
        statusMessage: String? = null,
        settingsMessage: String? = null,
        pttHistorySource: HistorySource? = null,
        pttHistoryNote: String = ""
    ) {
        if (!chartRepo.isLoaded()) return
        val locals = localOverrides.getAll()
        val merged = PttCalculator.mergeWithLocalOverrides(latestSt3Rows, locals)
        if (merged.hasLocalUpdates) {
            localOverrides.replaceAll(merged.updatedLocalRecords)
        }
        val finalCount = localOverrides.count()

        if (latestSt3Rows.isEmpty() && finalCount == 0) {
            _b50State.update { it.copy(report = null, statusMessage = statusMessage ?: it.statusMessage) }
            refreshHistoryStates(settingsMessage = settingsMessage)
            _settingsState.update { it.copy(localOverrideCount = finalCount) }
            rebuildCompletionReport()
            refreshOcrB50Impact()
            return
        }

        val report = PttCalculator.buildReportFromMerged(merged) { songId, rc ->
            chartRepo.findChart(songId, rc)
        }
        if (pttHistorySource != null) {
            historyStore.recordPttSnapshot(
                report = report,
                source = pttHistorySource,
                note = pttHistoryNote,
                force = false
            )
        } else if (historyStore.pttHistoryCount() == 0 && report.totalCount > 0) {
            historyStore.recordPttSnapshot(
                report = report,
                source = HistorySource.INITIAL,
                note = "初始记录",
                force = false
            )
        }
        historyStore.syncFromSt3AndReport(
            rawRows = emptyList(),
            report = report,
            isExplicitImport = false,
            chartLookup = { songId, rc -> chartRepo.findChart(songId, rc) }
        )
        _b50State.update {
            it.copy(
                report = report,
                statusMessage = statusMessage ?: it.statusMessage
            )
        }
        _settingsState.update { it.copy(localOverrideCount = finalCount) }
        refreshHistoryStates(settingsMessage = settingsMessage)
        rebuildCompletionReport()
        refreshOcrB50Impact()
    }

    fun findB50Rank(chartKey: String): Int? {
        val scores = _b50State.value.report?.allScores ?: return null
        val idx = scores.indexOfFirst { it.chart.key == chartKey }
        return if (idx >= 0) idx + 1 else null
    }

    fun exportCompletionReport(onShareReady: (Uri) -> Unit) {
        val report = _completionState.value.report ?: return
        viewModelScope.launch {
            _completionState.update { it.copy(isExporting = true, statusMessage = null, errorMessage = null) }
            runCatching {
                CompletionImageExporter.exportCompletionPng(
                    context = ctx,
                    report = report,
                    chartDbVersion = chartRepo.version(),
                    themeMode = settings.themeMode,
                    dynamicColor = settings.dynamicColorEnabled
                )
            }.onSuccess { exported ->
                val savedText = if (exported.gallerySaved) "并已保存到相册 Pictures/ArcHelper" else ""
                _completionState.update {
                    it.copy(
                        isExporting = false,
                        statusMessage = "已生成完成表图片$savedText"
                    )
                }
                onShareReady(exported.shareUri)
            }.onFailure { err ->
                _completionState.update {
                    it.copy(
                        isExporting = false,
                        errorMessage = "导出完成表失败：${err.message ?: err.javaClass.simpleName}"
                    )
                }
            }
        }
    }

    private fun rebuildCompletionReport() {
        if (!chartRepo.isLoaded()) return
        val cur = _completionState.value
        val rebuilt = CompletionCalculator.buildReport(
            allCharts = chartRepo.allCharts(),
            b50Report = _b50State.value.report,
            upperTenths = cur.upperTenths,
            lowerTenths = cur.lowerTenths,
            hideUnplayed = cur.hideUnplayed,
            difficultyFilter = cur.difficultyFilter,
            searchQuery = cur.searchQuery,
            sortMode = cur.sortMode
        )
        _completionState.update { it.copy(report = rebuilt) }
    }

    fun extractSt3ViaRoot() {
        viewModelScope.launch {
            performRootSt3Extract(
                statusPrefixBuilder = { bytes -> "已通过 Root 只读镜像提取 ST3 (${bytes / 1024} KB)" },
                historyNote = "Root 读取 ST3"
            )
        }
    }

    private suspend fun performRootSt3Extract(
        statusPrefixBuilder: (bytes: Long) -> String,
        historyNote: String
    ) {
        _b50State.update {
            it.copy(isLoading = true, errorTitle = null, errorDetail = null, statusMessage = null)
        }
        withContext(Dispatchers.IO) { chartRepo.ensureLoaded() }
        when (val res = RootSt3Extractor.extractFromRoot(ctx, settings.arcaeaPackage)) {
            is St3ExtractResult.Success -> {
                val now = System.currentTimeMillis()
                settings.lastSt3ImportMillis = now
                loadSnapshot(
                    dbFile = res.snapshotFile,
                    statusPrefix = statusPrefixBuilder(res.bytes),
                    isExplicitImport = true,
                    historySource = HistorySource.ST3_IMPORT,
                    historyNote = historyNote
                )
            }
            is St3ExtractResult.Failure -> {
                _b50State.update {
                    it.copy(
                        isLoading = false,
                        errorTitle = res.title,
                        errorDetail = res.detail
                    )
                }
            }
        }
    }

    fun importSt3FromUri(uri: Uri) {
        viewModelScope.launch {
            _b50State.update {
                it.copy(isLoading = true, errorTitle = null, errorDetail = null, statusMessage = null)
            }
            chartRepo.ensureLoaded()
            when (val res = RootSt3Extractor.importFromUri(ctx, uri)) {
                is St3ExtractResult.Success -> {
                    val now = System.currentTimeMillis()
                    settings.lastSt3ImportMillis = now
                    loadSnapshot(
                        dbFile = res.snapshotFile,
                        statusPrefix = "已导入 ST3 文件 (${res.bytes / 1024} KB)",
                        isExplicitImport = true,
                        historySource = HistorySource.ST3_IMPORT,
                        historyNote = "手动导入 ST3"
                    )
                }
                is St3ExtractResult.Failure -> {
                    _b50State.update {
                        it.copy(
                            isLoading = false,
                            errorTitle = res.title,
                            errorDetail = res.detail
                        )
                    }
                }
            }
        }
    }

    private suspend fun loadSnapshot(
        dbFile: File,
        statusPrefix: String,
        isExplicitImport: Boolean = true,
        historySource: HistorySource = HistorySource.ST3_IMPORT,
        historyNote: String = "",
        emitStatusMessage: Boolean = true
    ) {
        runCatching {
            withContext(Dispatchers.IO) { chartRepo.ensureLoaded() }
            val rows = St3DatabaseReader.readScores(dbFile)
            latestSt3Rows = rows
            val currentLocals = localOverrides.getAll()
            val merged = PttCalculator.mergeWithLocalOverrides(rows, currentLocals)
            if (merged.hasLocalUpdates) {
                withContext(Dispatchers.IO) {
                    localOverrides.replaceAll(merged.updatedLocalRecords)
                }
            }
            val report = PttCalculator.buildReportFromMerged(merged) { songId, rc ->
                chartRepo.findChart(songId, rc)
            }
            withContext(Dispatchers.IO) {
                val now = System.currentTimeMillis()
                if (isExplicitImport) {
                    historyStore.recordPttSnapshot(
                        report = report,
                        source = historySource,
                        note = historyNote,
                        timestampMillis = now,
                        force = false
                    )
                } else if (historyStore.pttHistoryCount() == 0 && report.totalCount > 0) {
                    historyStore.recordPttSnapshot(
                        report = report,
                        source = HistorySource.INITIAL,
                        note = historyNote.ifBlank { "初始存档" },
                        timestampMillis = now,
                        force = false
                    )
                }
                historyStore.syncFromSt3AndReport(
                    rawRows = rows,
                    report = report,
                    isExplicitImport = isExplicitImport,
                    importedAtMillis = now,
                    chartLookup = { songId, rc -> chartRepo.findChart(songId, rc) }
                )
            }
            Triple(report, merged.overriddenKeys.size, localOverrides.count())
        }.onSuccess { (report, activeOverrideCount, totalLocalCount) ->
            val overrideSuffix = if (activeOverrideCount > 0) " · 沿用 $activeOverrideCount 条本地记录" else ""
            _b50State.update {
                it.copy(
                    isLoading = false,
                    report = report,
                    lastImportedAt = settings.lastSt3ImportMillis,
                    statusMessage = if (emitStatusMessage) {
                        "$statusPrefix · 共解析 ${report.totalCount} 条成绩$overrideSuffix"
                    } else {
                        null
                    },
                    errorTitle = null,
                    errorDetail = null
                )
            }
            _settingsState.update { it.copy(localOverrideCount = totalLocalCount) }
            refreshHistoryStates()
            rebuildCompletionReport()
            refreshOcrB50Impact()
        }.onFailure { err ->
            _b50State.update {
                it.copy(
                    isLoading = false,
                    errorTitle = "解析 ST3 数据库失败",
                    errorDetail = err.message ?: err.javaClass.simpleName
                )
            }
            if (_b50State.value.report == null) {
                if (localOverrides.count() > 0) {
                    rebuildReportsFromCurrentRows()
                } else {
                    rebuildCompletionReport()
                }
            }
        }
    }

    fun exportB50Report(onShareReady: (Uri) -> Unit) {
        val report = _b50State.value.report ?: return
        viewModelScope.launch {
            _b50State.update { it.copy(isExporting = true, statusMessage = null) }
            runCatching {
                B50ImageExporter.exportReportPng(
                    context = ctx,
                    report = report,
                    chartDbVersion = chartRepo.version(),
                    themeMode = settings.themeMode,
                    dynamicColor = settings.dynamicColorEnabled
                )
            }.onSuccess { exported ->
                val savedText = if (exported.gallerySaved) "并已保存到相册 Pictures/ArcHelper" else ""
                _b50State.update {
                    it.copy(
                        isExporting = false,
                        lastExport = exported,
                        statusMessage = "已生成 B50 报告图$savedText"
                    )
                }
                onShareReady(exported.shareUri)
            }.onFailure { err ->
                _b50State.update {
                    it.copy(
                        isExporting = false,
                        errorTitle = "导出图片失败",
                        errorDetail = err.message ?: err.javaClass.simpleName
                    )
                }
            }
        }
    }

    /**
     * Immediately copies the incoming shared/picked URI into app cache so temporary URI
     * permissions do not expire across lifecycle or coroutine suspension.
     */
    fun onImageSelectedOrShared(uri: Uri, switchToOcrTab: Boolean = true) {
        if (switchToOcrTab) {
            _activeTab.value = MainTab.OCR
        }
        viewModelScope.launch {
            _ocrState.update { it.copy(isProcessing = true, errorMessage = null) }
            val cachedFile = withContext(Dispatchers.IO) {
                copyImageToCache(uri)
            }
            if (cachedFile == null) {
                _ocrState.update {
                    it.copy(
                        isProcessing = false,
                        errorMessage = "无法读取分享的图片，请重试或从相册重新选择。"
                    )
                }
                return@launch
            }
            _ocrState.update { it.copy(cachedImagePath = cachedFile.absolutePath) }
            runOcrOnCachedFile(cachedFile)
        }
    }

    fun retryLastOcr() {
        val path = _ocrState.value.cachedImagePath ?: return
        val file = File(path)
        if (!file.exists()) return
        viewModelScope.launch {
            _ocrState.update { it.copy(isProcessing = true, errorMessage = null) }
            runOcrOnCachedFile(file)
        }
    }

    private suspend fun runOcrOnCachedFile(file: File) {
        withContext(Dispatchers.IO) { chartRepo.ensureLoaded() }
        val apiKey = settings.deepSeekApiKey
        val bytes = withContext(Dispatchers.IO) { file.readBytes() }

        val ocrRes = ocrClient.recognizeFile(bytes, file.name, apiKey)
        ocrRes.onSuccess { rawText ->
            val parsed = ArcaeaOcrParser.parse(rawText)
            val candidates = SongMatcher.match(parsed, chartRepo.allCharts(), limit = 5)
            val selectedChart = candidates.firstOrNull()?.chart
            val score = parsed.score ?: 0
            val isClear = parsed.isClear
            val ptt = if (selectedChart != null && score > 0) {
                PttCalculator.calculatePlayPotential(score, selectedChart.constant, isClear)
            } else null
            val impact = if (selectedChart != null && ptt != null) {
                PttCalculator.simulateB50Impact(_b50State.value.report, selectedChart, ptt, score)
            } else null

            _ocrState.update {
                it.copy(
                    isProcessing = false,
                    errorMessage = null,
                    result = OcrAnalysisResult(
                        imagePath = file.absolutePath,
                        parsed = parsed,
                        candidates = candidates,
                        selectedChart = selectedChart,
                        effectiveScore = score,
                        effectiveIsClear = isClear,
                        playPotential = ptt,
                        grade = PttCalculator.gradeForScore(
                            score,
                            parsed.far ?: -1,
                            parsed.lost ?: -1
                        ),
                        b50Impact = impact
                    )
                )
            }
        }.onFailure { err ->
            _ocrState.update {
                it.copy(
                    isProcessing = false,
                    errorMessage = err.message ?: "OCR 请求失败"
                )
            }
        }
    }

    fun selectCandidateChart(chart: ChartRecord) {
        val current = _ocrState.value.result ?: return
        updateOcrCalculation(current, chart, current.effectiveScore, current.effectiveIsClear)
    }

    fun updateOcrScore(newScore: Int) {
        val current = _ocrState.value.result ?: return
        val clamped = newScore.coerceIn(0, 10_050_000)
        updateOcrCalculation(current, current.selectedChart, clamped, current.effectiveIsClear)
    }

    fun updateOcrClearStatus(isClear: Boolean) {
        val current = _ocrState.value.result ?: return
        updateOcrCalculation(current, current.selectedChart, current.effectiveScore, isClear)
    }

    private fun updateOcrCalculation(
        current: OcrAnalysisResult,
        chart: ChartRecord?,
        score: Int,
        isClear: Boolean
    ) {
        val ptt = if (chart != null && score > 0) {
            PttCalculator.calculatePlayPotential(score, chart.constant, isClear)
        } else null
        val impact = if (chart != null && ptt != null) {
            PttCalculator.simulateB50Impact(_b50State.value.report, chart, ptt, score)
        } else null
        _ocrState.update {
            it.copy(
                result = current.copy(
                    selectedChart = chart,
                    effectiveScore = score,
                    effectiveIsClear = isClear,
                    playPotential = ptt,
                    grade = PttCalculator.gradeForScore(score),
                    b50Impact = impact
                )
            )
        }
    }

    private fun refreshOcrB50Impact() {
        val current = _ocrState.value.result ?: return
        val chart = current.selectedChart ?: return
        val ptt = current.playPotential ?: return
        val impact = PttCalculator.simulateB50Impact(_b50State.value.report, chart, ptt, current.effectiveScore)
        _ocrState.update { it.copy(result = current.copy(b50Impact = impact)) }
    }

    fun searchAllCharts(query: String): List<ChartRecord> {
        val q = query.trim().lowercase()
        val all = chartRepo.allCharts()
        if (q.isEmpty()) return all.take(40)
        return all.filter { chart ->
            chart.displayTitle.lowercase().contains(q) ||
                chart.allTitles.any { it.lowercase().contains(q) } ||
                chart.displayArtist.lowercase().contains(q) ||
                chart.songId.lowercase().contains(q) ||
                chart.diff.lowercase() == q
        }.take(40)
    }

    fun saveSettings(apiKey: String, arcaeaPackage: String) {
        settings.deepSeekApiKey = apiKey
        settings.arcaeaPackage = arcaeaPackage
        _settingsState.update {
            it.copy(
                deepSeekApiKey = settings.deepSeekApiKey,
                arcaeaPackage = settings.arcaeaPackage,
                message = "设置已保存"
            )
        }
    }

    fun setAutoReadSt3OnLaunch(enabled: Boolean) {
        settings.autoReadSt3OnLaunch = enabled
        _settingsState.update { it.copy(autoReadSt3OnLaunch = enabled) }
    }

    fun setThemeMode(mode: ThemeMode) {
        settings.themeMode = mode
        _settingsState.update { it.copy(themeMode = mode) }
    }

    fun setDynamicColor(enabled: Boolean) {
        settings.dynamicColorEnabled = enabled
        _settingsState.update { it.copy(dynamicColorEnabled = enabled) }
    }

    fun updateChartDatabase() {
        viewModelScope.launch {
            _settingsState.update { it.copy(isUpdatingDb = true, message = null) }
            val res = chartRepo.updateFromSmartRte(ocrClient.okHttpClient())
            res.onSuccess { (ver, count) ->
                _settingsState.update {
                    it.copy(
                        isUpdatingDb = false,
                        chartDbVersion = ver,
                        chartDbUpdatedAt = chartRepo.updatedAt(),
                        chartCount = count,
                        message = "定数表已更新至 v$ver（共 $count 张谱面）"
                    )
                }
                val cachedSnap = RootSt3Extractor.snapshotFile(ctx)
                if (cachedSnap.exists() && RootSt3Extractor.isValidSqliteFile(cachedSnap)) {
                    loadSnapshot(
                        dbFile = cachedSnap,
                        statusPrefix = "已按新定数表重算 ST3 存档",
                        isExplicitImport = true,
                        historySource = HistorySource.DB_UPDATE,
                        historyNote = "定数表更新至 v$ver"
                    )
                } else {
                    rebuildCompletionReport()
                }
            }.onFailure { err ->
                _settingsState.update {
                    it.copy(
                        isUpdatingDb = false,
                        message = "更新失败：${err.message}"
                    )
                }
            }
        }
    }

    fun clearSettingsMessage() {
        _settingsState.update { it.copy(message = null) }
    }

    private fun copyImageToCache(uri: Uri): File? {
        return runCatching {
            val dir = File(ctx.cacheDir, "shared_ocr").apply { mkdirs() }
            // Keep cache tidy
            dir.listFiles()?.sortedByDescending { it.lastModified() }?.drop(5)?.forEach { it.delete() }
            val outFile = File(dir, "ocr_input_${System.currentTimeMillis()}.jpg")
            ctx.contentResolver.openInputStream(uri)?.use { input ->
                outFile.outputStream().use { output ->
                    input.copyTo(output)
                    output.flush()
                }
            } ?: return null
            if (outFile.length() == 0L) {
                outFile.delete()
                return null
            }
            outFile
        }.getOrNull()
    }
}
