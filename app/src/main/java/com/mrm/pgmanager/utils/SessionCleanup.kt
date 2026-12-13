package com.mrm.pgmanager.utils

import android.content.Context
import com.mrm.pgmanager.data.cache.PanelCache
import com.mrm.pgmanager.data.model.Session
import com.mrm.pgmanager.data.storage.SessionStore
import com.mrm.pgmanager.widget.PanelWidgetProvider
import com.mrm.pgmanager.work.BackupWorker
import com.mrm.pgmanager.work.MonitoringWorker

/**
 * Everything a session ending must clear besides the credential itself.
 *
 * Logout/expiry/account-deletion used to leave the offline caches, the
 * home-screen widget (panel host + stats), posted notifications
 * (usernames, debtor amounts) and the periodic jobs behind: the widget
 * kept showing a logged-out panel, notifications deep-linked into a
 * dead account, monitoring kept waking every 15 minutes, and automatic
 * backup kept writing (and pruning!) backups with the remaining or no
 * accounts. Jobs are rescheduled by the shell on the next login.
 */
object SessionCleanup {

    /** Logout: the active account was deleted from the saved list. */
    fun afterLogout(context: Context, store: SessionStore, removed: Session?) {
        if (removed != null) {
            store.invalidateUsersCache(removed)
            store.invalidateStatsCache(removed)
        }
        PanelCache.clear()
        NotificationHelper.cancelAll(context)
        cancelJobs(context)
        PanelWidgetProvider.updateAll(context)
    }

    /**
     * Session expiry (401): the account stays saved for prefilled
     * re-login, but its data surfaces and jobs stop. Callers that post a
     * "session expired" notification do so after this, so it survives.
     */
    fun afterExpiry(context: Context, store: SessionStore, expired: Session) {
        store.invalidateUsersCache(expired)
        store.invalidateStatsCache(expired)
        PanelCache.clear()
        NotificationHelper.cancelForAccount(context, expired, includeLegacySystem = true)
        cancelJobs(context)
        PanelWidgetProvider.updateAll(context)
    }

    /** A non-active saved account was deleted from the account list. */
    fun afterAccountDeleted(context: Context, store: SessionStore, deleted: Session) {
        store.invalidateUsersCache(deleted)
        store.invalidateStatsCache(deleted)
        NotificationHelper.cancelForAccount(context, deleted)
        if (store.read() == null) {
            PanelCache.clear()
            cancelJobs(context)
        }
        PanelWidgetProvider.updateAll(context)
    }

    /** No active session (e.g. restore replaced accounts with none). */
    fun afterNoSession(context: Context) {
        PanelCache.clear()
        NotificationHelper.cancelAll(context)
        cancelJobs(context)
        PanelWidgetProvider.updateAll(context)
    }

    fun cancelJobs(context: Context) {
        MonitoringWorker.cancel(context)
        BackupWorker.cancel(context)
    }
}
