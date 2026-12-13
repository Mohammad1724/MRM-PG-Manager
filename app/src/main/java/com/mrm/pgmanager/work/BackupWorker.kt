package com.mrm.pgmanager.work

import com.mrm.pgmanager.R

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.mrm.pgmanager.data.storage.SessionStore
import com.mrm.pgmanager.utils.BackupManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/**
 * Worker پشتیبان‌گیری خودکار در پس‌زمینه.
 * در صورت عدم انتخاب پوشه یا غیرفعال‌بودن بکاپ هیچ کاری نمی‌کند.
 */
class BackupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val ctx = applicationContext
        val store = SessionStore(ctx)
        var createdDocUri: Uri? = null
        try {
            if (!store.readBackupEnabled()) return@withContext Result.success()
            // Logged out / expired: never write (or prune!) a backup
            // with the remaining/no accounts. Jobs are cancelled on
            // logout/expiry; this covers a run already in flight.
            if (store.read() == null) return@withContext Result.success()
            val uriStr = store.readBackupUri() ?: run {
                store.saveBackupEnabled(false)
                store.saveLastBackupSuccess(false)
                store.saveLastBackupMessage(ctx.getString(R.string.set_bk_pick_first))
                return@withContext Result.failure()
            }
            if (!com.mrm.pgmanager.utils.backupDestinationReady(ctx, uriStr)) {
                store.saveBackupEnabled(false)
                store.saveLastBackupSuccess(false)
                store.saveLastBackupMessage(ctx.getString(R.string.ux_backup_not_ready))
                return@withContext Result.failure()
            }
            val interval = store.readBackupIntervalHours()
            if (interval <= 0) return@withContext Result.success()

            val uri = Uri.parse(uriStr)
            val cr = ctx.contentResolver
            // Take persistable permission if still valid
            runCatching {
                val takeFlags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                cr.takePersistableUriPermission(uri, takeFlags)
            }

            // Create new file in the directory
            val fileName = BackupManager.generateFileName()
            val newDocUri = DocumentsContract.createDocument(
                cr,
                DocumentsContract.buildDocumentUriUsingTree(uri, DocumentsContract.getTreeDocumentId(uri)),
                "application/octet-stream",
                fileName
            ) ?: return@withContext Result.retry()

            createdDocUri = newDocUri
            val password = store.readBackupPassword()
            val version = ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: ""
            // اگر جریان خروجی null شد نباید «موفق» ثبت شود: سندِ صفر بایتی حذف و
            // تلاش به‌وقتِ دیگری موکول می‌شود (مسیر دستیِ UI هم همین گارد را دارد).
            val os = cr.openOutputStream(newDocUri)
            if (os == null) {
                runCatching { cr.delete(newDocUri, null, null) }
                return@withContext Result.retry()
            }
            os.use { stream ->
                BackupManager.createBackup(ctx, stream, password, version)
            }

            // Prune old backups
            val keep = store.readBackupKeepCount()
            BackupManager.pruneBackups(
                ctx, uri, keep,
                protectDocId = runCatching {
                    DocumentsContract.getDocumentId(newDocUri)
                }.getOrNull()
            )

            store.saveLastBackupAt(System.currentTimeMillis())
            store.saveLastBackupSuccess(true)
            store.saveLastBackupMessage(applicationContext.getString(R.string.bk_auto_ok))
            Result.success()
        } catch (e: Exception) {
            createdDocUri?.let { uri -> runCatching { ctx.contentResolver.delete(uri, null, null) } }
            if (e is kotlinx.coroutines.CancellationException) throw e
            store.saveLastBackupSuccess(false)
            store.saveLastBackupMessage(
                applicationContext.getString(
                    R.string.bk_auto_failed,
                    com.mrm.pgmanager.utils.ApiErrorMapper.friendly(applicationContext, e, com.mrm.pgmanager.utils.ErrorOrigin.LOCAL)
                )
            )
            Result.failure()
        }
    }

    companion object {
        private const val UNIQUE_NAME = "mrm_periodic_backup"

        fun schedule(context: Context, hours: Int) {
            // Best-effort: WorkManager may be uninitialized (tests, restricted
            // startup). Scheduling must never crash restore/settings; the
            // next app start re-schedules from stored settings.
            val wm = runCatching { WorkManager.getInstance(context) }.getOrNull() ?: return
            if (hours <= 0 || !com.mrm.pgmanager.utils.backupDestinationReady(context, SessionStore(context).readBackupUri())) {
                runCatching { wm.cancelUniqueWork(UNIQUE_NAME) }
                return
            }
            // Backup is fully local (prefs -> chosen folder); requiring
            // network meant no backup at all while offline.
            val request = PeriodicWorkRequestBuilder<BackupWorker>(
                hours.toLong(), TimeUnit.HOURS,
                15L, TimeUnit.MINUTES
            ).build()
            runCatching {
                wm.enqueueUniquePeriodicWork(UNIQUE_NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
            }
        }

        fun cancel(context: Context) {
            runCatching { WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_NAME) }
        }
    }
}
