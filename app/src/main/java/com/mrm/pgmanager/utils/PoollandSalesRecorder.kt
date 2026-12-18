package com.mrm.pgmanager.utils

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.mrm.pgmanager.R
import com.mrm.pgmanager.data.api.PanelApi
import com.mrm.pgmanager.data.model.Session
import com.mrm.pgmanager.data.model.UserTemplateItem
import com.mrm.pgmanager.data.storage.SessionStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/**
 * Hands a completed panel sale to poolland via the `poolland://` deep
 * link. Callers invoke [recordAfterPanelSuccess] only after the panel
 * operation has fully succeeded (template apply including its usage
 * reset, or template creation); this object never decides that a sale
 * happened, it only delivers it.
 *
 * The panel result is independent of delivery: if poolland is absent or
 * the intent fails, the renewal/creation stays successful, the admin is
 * told by toast, and nothing retries — a retry loop could book the same
 * sale twice, and the panel operation must never be repeated for the
 * ledger's sake. A system [Toast] is used instead of the in-app feedback
 * bus because the caller's own success snackbar is posted right after
 * this returns and would replace (hide) an in-app error in the same
 * frame; the toast queue is independent and survives it.
 */
object PoollandSalesRecorder {

    /**
     * Record [usernames] sold [template] as one intent carrying every
     * event (bulk operations are a single delivery, never one intent per
     * user). [usernames] are final panel usernames for a renewal; for a
     * purchase pass the entered/generated names with
     * [applyTemplateAffixes] so the template's prefix/suffix are added.
     * [completedAtEpochMs] is when the panel operation completed, so the
     * computed expiry does not drift while a template fetch runs.
     *
     * Never throws for a delivery problem. Delivery runs
     * [NonCancellable]: the panel operation has already succeeded when
     * this is called, so leaving the screen or tapping stop in the
     * delivery window must not silently lose the sale.
     */
    suspend fun recordAfterPanelSuccess(
        context: Context,
        store: SessionStore,
        session: Session,
        kind: PoollandSaleKind,
        usernames: List<String>,
        template: UserTemplateItem,
        applyTemplateAffixes: Boolean = false,
        overrides: PoollandEventOverrides = PoollandEventOverrides(),
        completedAtEpochMs: Long = System.currentTimeMillis()
    ) = withContext(NonCancellable) {
        try {
            if (!store.readUiPrefs().poollandAutoRecordSales) return@withContext
            if (usernames.none { it.isNotBlank() }) return@withContext

            // A read_simple picker entry knows only id+name: its null
            // volume/duration/status/affixes are "unknown". One
            // best-effort fetch of the full template closes the gap;
            // roles without templates.read get a 403 and we fall back to
            // the loaded object instead of failing the delivery — the
            // extra request must never become a new failure mode for a
            // sale the panel already completed.
            val effectiveTemplate = if (template.detailsKnown) {
                template
            } else {
                try {
                    PanelApi.userTemplate(session, template.id)
                        .takeIf { it.id == template.id } ?: template
                } catch (e: Exception) {
                    template
                }
            }

            val finalNames = if (applyTemplateAffixes) {
                usernames.map { PoollandSalesPayload.createdUsername(it, effectiveTemplate) }
            } else {
                usernames
            }
            val events = PoollandSalesPayload.events(
                kind = kind,
                usernames = finalNames,
                template = effectiveTemplate,
                completedAtEpochMs = completedAtEpochMs,
                overrides = overrides
            )
            if (events.isEmpty()) return@withContext

            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(PoollandSalesPayload.uri(events)))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            withContext(Dispatchers.Main) {
                try {
                    context.startActivity(intent)
                } catch (e: Exception) {
                    // ActivityNotFoundException when poolland is absent,
                    // SecurityException and friends otherwise: same
                    // outcome — panel success stands, sale unrecorded,
                    // admin told once, no retry.
                    toast(context, R.string.poolland_record_failed)
                }
            }
        } catch (e: Exception) {
            // Encoding/setting surprises must not turn a completed panel
            // operation into a reported failure either.
            runCatching {
                withContext(Dispatchers.Main) { toast(context, R.string.poolland_record_failed) }
            }
        }
    }

    /**
     * The sale happened but cannot be recorded automatically (unknown or
     * unknowable usernames). Same independence rules: tell the admin
     * once, only when the setting is on, never retry.
     */
    suspend fun notifyNotRecorded(context: Context, store: SessionStore, messageRes: Int) =
        withContext(NonCancellable) {
            try {
                if (!store.readUiPrefs().poollandAutoRecordSales) return@withContext
                withContext(Dispatchers.Main) { toast(context, messageRes) }
            } catch (e: Exception) {
                // A failed notification about a failed recording has
                // nowhere further to report to; the panel result stands.
            }
        }

    private fun toast(context: Context, messageRes: Int) {
        Toast.makeText(context, context.getString(messageRes), Toast.LENGTH_LONG).show()
    }
}
