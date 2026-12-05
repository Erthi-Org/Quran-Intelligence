package org.erthi.quran.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.erthi.quran.R
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.net.URI
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import javax.net.ssl.HttpsURLConnection

internal class AppUpdates(private val context: Context) {
    private val feed = context.getString(R.string.update_feed)
    private val publicKey = context.getString(R.string.update_public_key)
    val enabled = feed.isNotEmpty() && publicKey.isNotEmpty()
    val installedName: String get() = installed().versionName.orEmpty()
    val installerAllowed: Boolean get() = context.packageManager.canRequestPackageInstalls()

    suspend fun check(): UpdateRelease? = withContext(Dispatchers.IO) {
        check(enabled)
        val origin = UpdateFeed.https(URI(feed))
        val scope = currentCoroutineContext()
        val envelope = fetch(origin) { input ->
            ByteArrayOutputStream().also {
                UpdateFeed.copy(input, it, UpdateFeed.maxEnvelopeBytes) { scope.ensureActive() }
            }.toString("UTF-8")
        }
        UpdateFeed.verify(
            envelope, origin, UpdateFeed.publicKey(publicKey), context.packageName,
            PackageInfoCompat.getLongVersionCode(installed()),
        )
    }

    suspend fun download(release: UpdateRelease): File = withContext(Dispatchers.IO) {
        check(enabled)
        val scope = currentCoroutineContext()
        val staging = File(context.cacheDir, "update-staging").apply { mkdirs() }
        val verified = File(context.cacheDir, "verified-updates").apply { mkdirs() }
        val pending = File.createTempFile("update-", ".apk", staging)
        try {
            val (size, digest) = fetch(release.apk) { input ->
                pending.outputStream().use { output ->
                    UpdateFeed.copy(input, output, release.size) { scope.ensureActive() }
                }
            }
            require(size == release.size && MessageDigest.isEqual(digest, release.sha256))
            val apk = requireNotNull(context.packageManager.getPackageArchiveInfo(pending.path, signatureFlags))
            val current = installed()
            require(apk.packageName == current.packageName &&
                PackageInfoCompat.getLongVersionCode(apk) == release.versionCode &&
                release.versionCode > PackageInfoCompat.getLongVersionCode(current))
            require(signers(apk).isNotEmpty() && signers(apk) == signers(current))
            scope.ensureActive()
            // Publish only verified data under the provider directory.
            val destination = File(verified, "${release.versionCode}-${release.sha256.joinToString("") { "%02x".format(it) }}.apk")
            Files.move(pending.toPath(), destination.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            verified.listFiles()?.filter { it != destination && it.name.endsWith(".apk") }?.forEach { it.delete() }
            destination
        } finally {
            pending.delete()
        }
    }

    fun installer(file: File): Intent = Intent(Intent.ACTION_VIEW)
        .setDataAndType(
            FileProvider.getUriForFile(context, "${context.packageName}.updates", file),
            "application/vnd.android.package-archive",
        )
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)

    @Suppress("DEPRECATION")
    private fun installed(): PackageInfo = context.packageManager.getPackageInfo(context.packageName, signatureFlags)

    @Suppress("DEPRECATION")
    private val signatureFlags: Int
        get() = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES

    @Suppress("DEPRECATION")
    private fun signers(info: PackageInfo): Set<String> =
        (if (Build.VERSION.SDK_INT >= 28) info.signingInfo?.apkContentsSigners else info.signatures)
            .orEmpty().map { it.toCharsString() }.toSet()

    private fun <T> fetch(uri: URI, read: (InputStream) -> T): T {
        val connection = UpdateFeed.https(uri).toURL().openConnection() as HttpsURLConnection
        try {
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 15_000
            connection.readTimeout = 20_000
            connection.useCaches = false
            check(connection.responseCode == 200)
            return connection.inputStream.use(read)
        } finally {
            connection.disconnect()
        }
    }
}

class UpdateFileProvider : FileProvider()
