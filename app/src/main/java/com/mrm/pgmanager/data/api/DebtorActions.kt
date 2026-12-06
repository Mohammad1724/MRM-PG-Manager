package com.mrm.pgmanager.data.api

import com.mrm.pgmanager.data.model.DebtorInfo
import com.mrm.pgmanager.data.model.PanelUser
import com.mrm.pgmanager.data.model.Session
import com.mrm.pgmanager.data.storage.SessionStore
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** مسیرِ واحدِ foreground و worker: هدف با شناسه و وضعیتِ تازه تطبیق داده می‌شود. */
internal object DebtorActions {
    suspend fun disableIfOverdue(session: Session, debt: DebtorInfo, afterHours: Int, store: SessionStore): Boolean {
        if (debt.userId <= 0L || debt.baseUrl != session.baseUrl || debt.autoDisabled || !debt.isOverdue(afterHours)) return false
        if (!isCurrent(session, debt, store)) return false
        val user = PanelApi.user(session, reference(debt))
        if (!debt.matchesUser(session.baseUrl, user.id, user.username) || user.status == "disabled") return false
        currentCoroutineContext().ensureActive()
        if (!isCurrent(session, debt, store)) return false
        PanelApi.setDisabled(session, user, true)
        // فقط قطعِ موفقِ همین بدهی مالکیت می‌گیرد؛ پاسخِ دیررس رکورد را احیا نمی‌کند.
        return store.markDebtorAutoDisabled(session, debt)
    }

    suspend fun enableAfterClear(session: Session, debt: DebtorInfo, store: SessionStore): Boolean {
        if (!debt.canAutoEnable(session.baseUrl, debt.userId, debt.username)) return false
        if (store.read() != session || store.getDebtor(debt.baseUrl, debt.username) != null) return false
        val user = PanelApi.user(session, reference(debt))
        if (!debt.canAutoEnable(session.baseUrl, user.id, user.username) || user.status != "disabled") return false
        currentCoroutineContext().ensureActive()
        if (store.read() != session || store.getDebtor(debt.baseUrl, debt.username) != null) return false
        PanelApi.setDisabled(session, user, false)
        return store.read() == session
    }

    private fun isCurrent(session: Session, debt: DebtorInfo, store: SessionStore): Boolean =
        store.read() == session && store.getDebtor(debt.baseUrl, debt.username) == debt

    private fun reference(debt: DebtorInfo) = PanelUser(
        id = debt.userId, username = debt.username, status = "", usedTraffic = 0L,
        dataLimit = 0L, expire = null, createdAt = null
    )
}
