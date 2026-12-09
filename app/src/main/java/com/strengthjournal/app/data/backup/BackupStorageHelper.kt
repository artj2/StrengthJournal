package com.strengthjournal.app.data.backup

import android.content.Context
import com.strengthjournal.app.data.local.StrengthJournalDatabase
import com.strengthjournal.app.util.AppLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

object BackupStorageHelper {
    private const val TAG = "BackupStorageHelper"
    const val DB_NAME = "strength_journal.db"
    const val ANDROID_AUTO_BACKUP_QUOTA_BYTES: Long = 25L * 1024L * 1024L // 25 MB

    suspend fun measureBackupSizeBytes(context: Context): Long = withContext(Dispatchers.IO) {
        measureBackupSizeBytesSync(context)
    }

    fun measureBackupSizeBytesSync(context: Context): Long {
        val appContext = context.applicationContext
        val dbFile = appContext.getDatabasePath(DB_NAME)
        val dbWalFile = File("${dbFile.path}-wal")
        val dbShmFile = File("${dbFile.path}-shm")
        val settingsPrefsFile = File(appContext.filesDir, "datastore/settings_prefs.preferences_pb")

        return listOf(dbFile, dbWalFile, dbShmFile, settingsPrefsFile)
            .filter { it.exists() && it.isFile }
            .sumOf { it.length().coerceAtLeast(0L) }
    }

    suspend fun checkpointAndCompactDatabase(
        database: StrengthJournalDatabase,
        context: Context
    ): Long = withContext(Dispatchers.IO) {
        try {
            val writableDb = database.openHelper.writableDatabase
            writableDb.query("PRAGMA wal_checkpoint(TRUNCATE)").use { it.moveToFirst() }
            writableDb.execSQL("VACUUM")
            writableDb.query("PRAGMA wal_checkpoint(TRUNCATE)").use { it.moveToFirst() }
        } catch (e: Exception) {
            AppLog.w(TAG, "Database compaction failed: ${e::class.java.simpleName}", e)
        }
        measureBackupSizeBytesSync(context)
    }

    fun checkpointWalSync(context: Context) {
        try {
            val dbFile = context.applicationContext.getDatabasePath(DB_NAME)
            if (!dbFile.exists()) return
            val db = StrengthJournalDatabase.getInstance(context.applicationContext)
            db.openHelper.writableDatabase
                .query("PRAGMA wal_checkpoint(TRUNCATE)")
                .use { it.moveToFirst() }
        } catch (e: Exception) {
            AppLog.w(TAG, "WAL checkpoint before backup failed: ${e::class.java.simpleName}")
        }
    }
}
