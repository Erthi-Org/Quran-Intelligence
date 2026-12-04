package org.erthi.quran.data

import java.io.IOException
import java.net.URI
import java.util.UUID
import javax.net.ssl.HttpsURLConnection
import org.json.JSONObject

internal val supportTypes = linkedMapOf("idea" to "اقتراح", "complaint" to "شكوى",
    "question" to "استفسار", "bug" to "بلاغ عن مشكلة")

internal data class SupportDraft(
    val name: String, val email: String, val kind: String, val subject: String, val message: String,
) {
    fun errors(): Map<String, String> = buildMap {
        if (!android.util.Patterns.EMAIL_ADDRESS.matcher(email.trim()).matches() ||
            email.length > 254 || email.any { it == '\r' || it == '\n' }) {
            put("email", "أدخل بريدًا إلكترونيًا صحيحًا")
        }
        if (subject.isBlank() || subject.length > 140 || subject.any { it == '\r' || it == '\n' }) {
            put("subject", "أدخل موضوعًا في سطر واحد")
        }
        if (message.isBlank() || message.length > 3000) put("message", "أدخل نص الرسالة")
    }

    fun encode() = JSONObject().put("name", name.trim()).put("email", email.trim())
        .put("kind", kind).put("subject", subject.trim()).put("message", message.trim()).toString()
}

internal enum class SupportResult { ACCEPTED, UNCONFIGURED, REJECTED, THROTTLED, UNAVAILABLE }

internal fun sendSupport(endpoint: String, draft: SupportDraft, request: String): SupportResult {
    if (endpoint.isBlank()) return SupportResult.UNCONFIGURED
    require(draft.errors().isEmpty() && draft.kind in supportTypes)
    require(UUID.fromString(request).toString() == request)
    val uri = URI(endpoint)
    require(uri.scheme == "https" && uri.host != null && uri.rawUserInfo == null &&
        uri.rawQuery == null && uri.rawFragment == null)
    val connection = uri.toURL().openConnection() as HttpsURLConnection
    try {
        connection.instanceFollowRedirects = false
        connection.connectTimeout = 12_000
        connection.readTimeout = 15_000
        connection.requestMethod = "POST"
        connection.doOutput = true
        connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
        connection.setRequestProperty("Idempotency-Key", request)
        val body = draft.encode().toByteArray(Charsets.UTF_8)
        connection.setFixedLengthStreamingMode(body.size)
        connection.outputStream.use { it.write(body) }
        return when (connection.responseCode) {
            202 -> SupportResult.ACCEPTED
            429 -> SupportResult.THROTTLED
            400, 409, 413, 422 -> SupportResult.REJECTED
            else -> SupportResult.UNAVAILABLE
        }
    } catch (_: IOException) {
        return SupportResult.UNAVAILABLE
    } finally {
        connection.disconnect()
    }
}
