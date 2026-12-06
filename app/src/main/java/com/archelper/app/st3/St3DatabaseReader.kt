package com.archelper.app.st3

import android.database.sqlite.SQLiteDatabase
import com.archelper.app.core.model.RawScoreRow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

object St3DatabaseReader {

    private const val QUERY_SCORES = """
        SELECT
            s.songId,
            s.songDifficulty,
            s.score,
            s.perfectCount,
            s.shinyPerfectCount,
            s.nearCount,
            s.missCount,
            s.date,
            s.health,
            COALESCE(c.clearType, CASE WHEN s.score >= 7000000 THEN 1 ELSE 0 END) AS clearType
        FROM scores s
        LEFT JOIN cleartypes c
            ON s.songId = c.songId AND s.songDifficulty = c.songDifficulty
    """

    suspend fun readScores(dbFile: File): List<RawScoreRow> = withContext(Dispatchers.IO) {
        require(dbFile.exists()) { "ST3 snapshot does not exist: ${dbFile.absolutePath}" }
        val db = SQLiteDatabase.openDatabase(
            dbFile.absolutePath,
            null,
            SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS
        )
        try {
            val out = ArrayList<RawScoreRow>(400)
            db.rawQuery(QUERY_SCORES, null).use { cursor ->
                while (cursor.moveToNext()) {
                    val songId = cursor.getString(0) ?: continue
                    out.add(
                        RawScoreRow(
                            songId = songId,
                            songDifficulty = cursor.getInt(1),
                            score = cursor.getInt(2),
                            perfectCount = cursor.getInt(3),
                            shinyPerfectCount = cursor.getInt(4),
                            nearCount = cursor.getInt(5),
                            missCount = cursor.getInt(6),
                            date = cursor.getLong(7),
                            health = cursor.getInt(8),
                            clearType = cursor.getInt(9)
                        )
                    )
                }
            }
            out
        } finally {
            db.close()
        }
    }
}
