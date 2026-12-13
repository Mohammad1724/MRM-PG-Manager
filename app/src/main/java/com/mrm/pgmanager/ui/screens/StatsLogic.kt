package com.mrm.pgmanager.ui.screens

import com.mrm.pgmanager.data.model.PanelNode

/**
 * نگهبانِ نسل برای درخواست‌های هم‌پوشان: هر بارگذاریِ تازه یک توکن می‌گیرد و
 * فقط پاسخِ آخرین نسل اجازه دارد روی state بنشیند؛ پاسخِ کهنه‌ای که دیرتر
 * می‌رسد دادهٔ تازه‌تر را بازنویسی نمی‌کند. خالص و تست‌پذیر در JVM.
 */
internal class GenerationGuard {
    private var current = 0L
    fun next(): Long = ++current
    fun isCurrent(token: Long): Boolean = token == current
}

/**
 * تعمیرِ نودِ انتخاب‌شده بعد از تازه‌شدنِ فهرست: اگر نود حذف شده باشد انتخاب
 * به «همهٔ گره‌ها» (null) برمی‌گردد و اگر نامش عوض شده باشد نمونهٔ تازهٔ همان
 * id جایگزین می‌شود تا برچسبِ قدیمی روی فیلتر نماند.
 */
internal fun repairSelectedNode(selected: PanelNode?, nodes: List<PanelNode>): PanelNode? =
    selected?.let { sel -> nodes.firstOrNull { it.id == sel.id } }

/**
 * گذارِ latch هشدار: (آیا همین حالا هشدار صادر شود، مقدارِ تازهٔ latch).
 * تا وقتی شرط برقرار است فقط یک‌بار؛ با برطرف‌شدن شرط latch آزاد می‌شود.
 * مقدارِ latch از حافظهٔ ماندگار می‌آید، نه remember، تا رفت‌وبرگشتِ تب
 * هشدار را تکرار نکند.
 */
internal fun alertTransition(condition: Boolean, latched: Boolean): Pair<Boolean, Boolean> =
    (condition && !latched) to condition

/** How one node's live-stats row must read; never conflates the causes. */
internal enum class NodeLivePresentation {
    /** Realtime values are present and may be shown. */
    Live,
    /** Disabled nodes have no realtime stats by design — not unreachable. */
    Disabled,
    /** No nodes.stats permission: live stats were never requested. */
    NoPermission,
    /** First realtime answer still in flight. */
    Loading,
    /** The realtime request itself failed; the node may be fine. */
    RequestFailed,
    /** Realtime answered and this (enabled) node had no entry. */
    Unreachable
}

internal fun nodeLivePresentation(
    status: String,
    canNodeStats: Boolean,
    loaded: Boolean,
    requestFailed: Boolean,
    hasLive: Boolean
): NodeLivePresentation = when {
    status == "disabled" -> NodeLivePresentation.Disabled
    !canNodeStats -> NodeLivePresentation.NoPermission
    hasLive -> NodeLivePresentation.Live
    requestFailed -> NodeLivePresentation.RequestFailed
    !loaded -> NodeLivePresentation.Loading
    else -> NodeLivePresentation.Unreachable
}
