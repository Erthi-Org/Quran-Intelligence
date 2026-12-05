package org.erthi.quran

import org.erthi.quran.update.UpdateFeed
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.URI
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.util.Base64

class UpdateFeedTest {
    private val origin = URI("https://updates.example.org/manifest.json")
    private val signer = KeyPairGenerator.getInstance("EC").apply {
        initialize(ECGenParameterSpec("secp256r1"))
    }.generateKeyPair()
    private val key = UpdateFeed.publicKey(Base64.getEncoder().encodeToString(signer.public.encoded))

    @Test fun checksSignatureBeforeAcceptingOnlyNewerVersion() {
        val valid = envelope(payload())
        val release = requireNotNull(verify(valid, 6))
        assertEquals(7L, release.versionCode)
        assertEquals("تحسينات", release.notes)
        assertNull(verify(valid, 7))
        assertNull(verify(valid, 8))

        val changed = JSONObject(valid).put("payload", encode(payload().put("notes", "modified")))
        assertThrows(IllegalArgumentException::class.java) { verify(changed.toString(), 6) }
    }

    @Test fun rejectsSignedWrongPackageUnsafeOriginAndOversizedArtifact() {
        listOf(
            payload().put("packageName", "org.example.other"),
            payload().put("apkUrl", "http://updates.example.org/update.apk"),
            payload().put("apkUrl", "https://other.example.org/update.apk"),
            payload().put("apkUrl", "https://updates.example.org:444/update.apk"),
            payload().put("size", 300 * 1024 * 1024),
        ).forEach { fields ->
            assertThrows(IllegalArgumentException::class.java) { verify(envelope(fields), 6) }
        }
    }

    @Test fun boundCopyRejectsOversizedDataAndReturnsDigestForVerification() {
        val apk = byteArrayOf(1, 2, 3)
        val output = ByteArrayOutputStream()
        val (length, digest) = UpdateFeed.copy(apk.inputStream(), output, 3) {}
        assertEquals(3L, length)
        assertArrayEquals(apk, output.toByteArray())
        assertArrayEquals(MessageDigest.getInstance("SHA-256").digest(apk), digest)
        assertThrows(IOException::class.java) {
            UpdateFeed.copy(apk.inputStream(), ByteArrayOutputStream(), 2) {}
        }
    }

    private fun verify(envelope: String, installed: Long) =
        UpdateFeed.verify(envelope, origin, key, "org.erthi.quran", installed)

    private fun payload() = JSONObject()
        .put("schema", 1)
        .put("packageName", "org.erthi.quran")
        .put("versionCode", 7)
        .put("versionName", "0.1.0-dev.7")
        .put("notes", "تحسينات")
        .put("apkUrl", "https://updates.example.org/update.apk")
        .put("size", 3)
        .put("sha256", "af".repeat(32))

    private fun encode(payload: JSONObject) =
        Base64.getEncoder().encodeToString(payload.toString().toByteArray(Charsets.UTF_8))

    private fun envelope(payload: JSONObject): String {
        val value = encode(payload)
        val signature = Signature.getInstance("SHA256withECDSA").run {
            initSign(signer.private)
            update(Base64.getDecoder().decode(value))
            sign()
        }
        return JSONObject().put("payload", value)
            .put("signature", Base64.getEncoder().encodeToString(signature)).toString()
    }
}
