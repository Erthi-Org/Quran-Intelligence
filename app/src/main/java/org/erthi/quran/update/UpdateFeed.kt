package org.erthi.quran.update

import org.json.JSONObject
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.URI
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.PublicKey
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.Base64

internal data class UpdateRelease(
    val versionCode: Long,
    val versionName: String,
    val notes: String,
    val apk: URI,
    val size: Long,
    val sha256: ByteArray,
)

internal object UpdateFeed {
    const val maxEnvelopeBytes = 64 * 1024L
    private const val maxApkBytes = 256 * 1024 * 1024L

    fun publicKey(encoded: String): PublicKey = KeyFactory.getInstance("EC")
        .generatePublic(X509EncodedKeySpec(Base64.getDecoder().decode(encoded)))

    fun https(uri: URI): URI {
        require(uri.scheme == "https" && uri.host != null && uri.userInfo == null &&
            uri.fragment == null && uri.query == null && !uri.rawPath.isNullOrEmpty())
        return uri
    }

    fun verify(
        envelope: String,
        origin: URI,
        key: PublicKey,
        packageName: String,
        installedVersion: Long,
    ): UpdateRelease? {
        val body = JSONObject(envelope)
        val decoder = Base64.getDecoder()
        val payload = decoder.decode(body.getString("payload"))
        val signature = decoder.decode(body.getString("signature"))
        require(Signature.getInstance("SHA256withECDSA").run {
            initVerify(key)
            update(payload)
            verify(signature)
        })
        val fields = JSONObject(payload.toString(Charsets.UTF_8))
        require(fields.get("schema") == 1 && fields.getString("packageName") == packageName)
        val version = integer(fields, "versionCode")
        require(version in 1..2_100_000_000L)
        val apk = https(URI(fields.getString("apkUrl")))
        require(apk.host.equals(origin.host, ignoreCase = true) &&
            (if (apk.port == -1) 443 else apk.port) == (if (origin.port == -1) 443 else origin.port))
        val size = integer(fields, "size")
        require(size in 1..maxApkBytes)
        val versionName = fields.getString("versionName").also { require(it.length in 1..80) }
        val notes = fields.getString("notes").also { require(it.length <= 4000) }
        val checksum = fields.getString("sha256")
        require(checksum.matches(Regex("[a-fA-F0-9]{64}")))
        val digest = ByteArray(32) { index -> checksum.substring(index * 2, index * 2 + 2).toInt(16).toByte() }
        return if (version > installedVersion) UpdateRelease(version, versionName, notes, apk, size, digest) else null
    }

    private fun integer(fields: JSONObject, name: String): Long = when (val value = fields.get(name)) {
        is Int -> value.toLong()
        is Long -> value
        else -> error("Expected an integer in the update manifest")
    }

    fun copy(input: InputStream, output: OutputStream, limit: Long, checkActive: () -> Unit): Pair<Long, ByteArray> {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(64 * 1024)
        var size = 0L
        while (true) {
            checkActive()
            val count = input.read(buffer)
            if (count == -1) break
            size += count
            if (size > limit) throw IOException("Update exceeds its size limit")
            output.write(buffer, 0, count)
            digest.update(buffer, 0, count)
        }
        return size to digest.digest()
    }
}
