package com.mrm.pgmanager.data.model

/**
 * Applies the admin's stored drag order to a template list: known ids
 * in stored order first, then templates the order does not know yet
 * (newly created) in panel order at the end. Deleted ids in the
 * stored order simply drop out. Stable for equal/unknown entries.
 */
internal fun List<UserTemplateItem>.inStoredTemplateOrder(orderIds: List<Int>): List<UserTemplateItem> {
    if (orderIds.isEmpty()) return this
    val rank = orderIds.withIndex().associate { (index, id) -> id to index }
    return sortedBy { rank[it.id] ?: Int.MAX_VALUE }
}
