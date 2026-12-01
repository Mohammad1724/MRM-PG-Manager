package com.mrm.pgmanager.data.api

import android.util.JsonReader
import android.util.JsonToken
import java.io.StringReader
import java.math.BigInteger

internal data class InboundDetail(
    val tag: String,
    val protocol: String,
    val network: String?,
    /** پورتِ گوش‌دادن — فقط از کانفیگِ کور می‌آید؛ اندپوینتِ details آن را ندارد. */
    val port: Int? = null,
    /** امنیتِ استریم (`tls`/`reality`/`none`) — از details، وگرنه از کانفیگِ کور. */
    val security: String? = null,
    /** فینگرپرینتِ TLS — فقط اندپوینتِ details می‌دهد (`fp` در خروجیِ کور). */
    val fingerprint: String? = null,
    /** کوری که این اینباند در کانفیگش است؛ برای اینباندهایِ فقط-details تهی است. */
    val coreId: Int? = null,
    val coreName: String? = null
)

/**
 * اینباندهایِ داخلِ کانفیگِ یک کور (همان چیزی که تبِ Inbounds پنل نشان می‌دهد).
 *
 * اندپوینتِ `/inbounds/details` عمداً اینباندِ داخلیِ `api` را برنمی‌گرداند و
 * پورت هم ندارد؛ موجودیِ کامل فقط از کانفیگِ کورهاست. کانفیگِ خراب یا بدونِ
 * اینباند، لیستِ خالی می‌دهد تا ادغام به دادهٔ اندپوینت برگردد.
 */
internal fun parseCoreInbounds(
    configJson: String,
    coreId: Int? = null,
    coreName: String? = null
): List<InboundDetail> = runCatching {
    val inbounds = org.json.JSONObject(configJson).optJSONArray("inbounds") ?: return emptyList()
    val result = mutableListOf<InboundDetail>()
    for (i in 0 until inbounds.length()) {
        val item = inbounds.optJSONObject(i) ?: continue
        val tag = item.optString("tag").takeIf { it.isNotBlank() } ?: continue
        val stream = item.optJSONObject("streamSettings")
        val network = stream?.optString("network")?.takeIf { it.isNotBlank() }
        val security = stream?.optString("security")?.takeIf { it.isNotBlank() }
        val port = item.optInt("port", 0).takeIf { it > 0 }
        result += InboundDetail(tag, item.optString("protocol"), network, port, security, coreId = coreId, coreName = coreName)
    }
    result
}.getOrDefault(emptyList())

/**
 * ادغامِ موجودیِ کانفیگ با جزئیاتِ اندپوینت: ترتیب و کامل‌بودن از کانفیگ،
 * فیلدهایِ غنی (network/security) از اندپوینت؛ تگ‌هایِ فقط-اندپوینت تهِ لیست.
 */
internal fun mergeInboundInventory(
    details: List<InboundDetail>,
    coreInbounds: List<InboundDetail>
): List<InboundDetail> {
    if (coreInbounds.isEmpty()) return details
    val byTag = details.associateBy { it.tag }
    val seen = mutableSetOf<String>()
    val merged = mutableListOf<InboundDetail>()
    for (core in coreInbounds) {
        if (!seen.add(core.tag)) continue
        val detail = byTag[core.tag]
        merged += if (detail != null) {
            detail.copy(
                network = detail.network ?: core.network,
                port = core.port,
                security = detail.security ?: core.security,
                coreId = core.coreId,
                coreName = core.coreName
            )
        } else core
    }
    for (detail in details) if (seen.add(detail.tag)) merged += detail
    return merged
}

/** BigInteger preserves the full IPv6 pool size reported by the panel. */
internal data class WireGuardSubnet(
    val subnet: String,
    val interfaceTags: List<String>,
    val capacity: BigInteger,
    val used: BigInteger,
    val free: BigInteger,
    val freeIps: List<String>
)

private inline fun <T> readInfraArray(raw: String, readItem: (JsonReader) -> T): List<T> {
    try {
        JsonReader(StringReader(raw)).use { reader ->
            val result = mutableListOf<T>()
            reader.beginArray()
            while (reader.hasNext()) result.add(readItem(reader))
            reader.endArray()
            require(reader.peek() == JsonToken.END_DOCUMENT)
            return result
        }
    } catch (_: Exception) {
        throw IllegalArgumentException("Invalid infrastructure response")
    }
}

private fun JsonReader.stringValue(): String {
    require(peek() == JsonToken.STRING)
    return nextString()
}

private fun JsonReader.stringList(): List<String> {
    val values = mutableListOf<String>()
    beginArray()
    while (hasNext()) values.add(stringValue())
    endArray()
    return values
}

private fun JsonReader.nonNegativeInteger(): BigInteger {
    require(peek() == JsonToken.NUMBER)
    val text = nextString()
    // IPv6 needs at most 39 decimal digits; allow headroom without accepting unbounded numbers.
    require(text.length in 1..128 && text.all { it in '0'..'9' })
    return BigInteger(text)
}

internal fun parseInboundDetails(raw: String): List<InboundDetail> = readInfraArray(raw) { reader ->
    var tag: String? = null
    var protocol: String? = null
    var network: String? = null
    var security: String? = null
    var fingerprint: String? = null
    val seen = mutableSetOf<String>()
    reader.beginObject()
    while (reader.hasNext()) {
        val field = reader.nextName()
        require(seen.add(field))
        when (field) {
            "tag" -> tag = reader.stringValue()
            "protocol" -> protocol = reader.stringValue()
            "network" -> network = if (reader.peek() == JsonToken.NULL) { reader.nextNull(); null } else reader.stringValue()
            "security" -> security = if (reader.peek() == JsonToken.NULL) { reader.nextNull(); null } else reader.stringValue()
            "fingerprint" -> fingerprint = if (reader.peek() == JsonToken.NULL) { reader.nextNull(); null } else reader.stringValue()
            else -> reader.skipValue()
        }
    }
    reader.endObject()
    InboundDetail(requireNotNull(tag), requireNotNull(protocol), network, security = security, fingerprint = fingerprint)
}

internal fun parseWireGuardSubnets(raw: String): List<WireGuardSubnet> = readInfraArray(raw) { reader ->
    var subnet: String? = null
    var tags: List<String>? = null
    var capacity: BigInteger? = null
    var used: BigInteger? = null
    var free: BigInteger? = null
    var freeIps: List<String>? = null
    val seen = mutableSetOf<String>()
    reader.beginObject()
    while (reader.hasNext()) {
        val field = reader.nextName()
        require(seen.add(field))
        when (field) {
            "subnet" -> subnet = reader.stringValue()
            "interface_tags" -> tags = reader.stringList()
            "capacity" -> capacity = reader.nonNegativeInteger()
            "used" -> used = reader.nonNegativeInteger()
            "free" -> free = reader.nonNegativeInteger()
            "free_ips" -> freeIps = reader.stringList()
            else -> reader.skipValue()
        }
    }
    reader.endObject()
    WireGuardSubnet(requireNotNull(subnet), requireNotNull(tags), requireNotNull(capacity),
        requireNotNull(used), requireNotNull(free), requireNotNull(freeIps))
}
