package com.mrm.pgmanager.utils

import com.mrm.pgmanager.data.model.Session
import java.nio.ByteBuffer
import java.security.MessageDigest

/** Non-secret account identity: credential rotation does not change notification ownership. */
internal fun notificationAccountKey(session: Session): String {
    val digest = MessageDigest.getInstance("SHA-256")
    for (value in listOf(session.baseUrl.trimEnd('/'), session.username, if (session.isApiKey) "api_key" else "password")) {
        val bytes = value.toByteArray(Charsets.UTF_8)
        digest.update(ByteBuffer.allocate(4).putInt(bytes.size).array()); digest.update(bytes)
    }
    return digest.digest().joinToString("") { "%02x".format(it.toInt() and 255) }
}

internal data class NotificationTarget(
    val destination: String,
    val username: String,
    val accountKey: String?,
    val userId: Long?,
    val kind: String? = null
) {
    fun belongsTo(session: Session): Boolean = accountKey != null && accountKey == notificationAccountKey(session)
    fun matches(id: Long, name: String): Boolean = userId != null && userId == id && username == name
}
