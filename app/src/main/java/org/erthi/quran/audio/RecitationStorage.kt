package org.erthi.quran.audio

import android.content.Context
import java.io.File
import java.io.IOException
import java.net.URI
import java.security.MessageDigest
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.erthi.quran.core.AudioFile

internal fun approvedAudioUrl(value: String): URI = URI(value).also { uri ->
    require(uri.scheme == "https")
    require(uri.userInfo == null && uri.port == -1 && uri.fragment == null && uri.query == null)
    val path = requireNotNull(uri.path)
    require(uri.normalize().path == path)
    require((uri.host == "upload.wikimedia.org" && path.startsWith("/wikipedia/commons/")) ||
        isFoundationAudioHost(uri.host, path))
}

internal data class DownloadStatus(val audio: AudioFile, val progress: Int? = null, val failed: Boolean = false)

internal class RecitationStorage(context: Context, private val scope: CoroutineScope) {
    private val directory = File(context.filesDir, "recitations")
    private val mutableStatus = MutableStateFlow<DownloadStatus?>(null)
    val status = mutableStatus.asStateFlow()
    private var activeJob: Job? = null

    fun localFile(audio: AudioFile): File? = target(audio)?.takeIf { it.isFile && it.length() == audio.size }

    fun start(audio: AudioFile) {
        val destination = target(audio) ?: return
        if (activeJob?.isActive == true || localFile(audio) != null) return
        mutableStatus.value = DownloadStatus(audio, progress = 0)
        activeJob = scope.launch {
            try {
                fetch(audio, destination)
                mutableStatus.value = DownloadStatus(audio, progress = 100)
            } catch (error: CancellationException) {
                mutableStatus.value = null
                throw error
            } catch (_: Exception) {
                mutableStatus.value = DownloadStatus(audio, failed = true)
            }
        }
    }

    fun cancel() = activeJob?.cancel()

    fun delete(audio: AudioFile) {
        if (activeJob?.isActive == true) return
        val file = localFile(audio) ?: return
        scope.launch {
            val deleted = withContext(Dispatchers.IO) { file.delete() }
            mutableStatus.value = DownloadStatus(audio, failed = !deleted)
        }
    }

    private fun target(audio: AudioFile): File? {
        val hash = audio.sha256?.takeIf { it.matches(Regex("[a-f0-9]{64}")) } ?: return null
        if (audio.size == null || audio.size !in 1L..150_000_000L) return null
        return File(directory, "$hash.mp3")
    }

    private suspend fun fetch(audio: AudioFile, destination: File) = withContext(Dispatchers.IO) {
        val expected = requireNotNull(audio.size)
        require(approvedAudioUrl(audio.url).host == "upload.wikimedia.org")
        if (!directory.isDirectory && !directory.mkdirs()) throw IOException("Audio directory unavailable")
        val partial = File(destination.parentFile, destination.name + ".part")
        val connection = approvedAudioUrl(audio.url).toURL().openConnection() as HttpsURLConnection
        try {
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 12_000
            connection.readTimeout = 12_000
            connection.setRequestProperty("User-Agent", "ErthiAyat/0.1 (https://github.com/Erthi-Org/Quran-Intelligence)")
            connection.setRequestProperty("Accept-Encoding", "identity")
            audio.entityTag?.let { connection.setRequestProperty("If-Match", it) }
            if (connection.responseCode != 200) throw IOException("Audio server rejected request")
            val digest = MessageDigest.getInstance("SHA-256")
            var bytes = 0L
            var progress = 0
            connection.inputStream.use { input ->
                partial.outputStream().use { output ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    while (true) {
                        ensureActive()
                        val count = input.read(buffer)
                        if (count < 0) break
                        bytes += count
                        if (bytes > expected) throw IOException("Unexpected audio size")
                        digest.update(buffer, 0, count)
                        output.write(buffer, 0, count)
                        val percent = (100 * bytes / expected).toInt().coerceAtMost(99)
                        if (percent != progress) {
                            progress = percent
                            mutableStatus.value = DownloadStatus(audio, progress = progress)
                        }
                    }
                }
            }
            val hash = digest.digest().joinToString("") { "%02x".format(it) }
            if (bytes != expected || hash != audio.sha256) throw IOException("Audio integrity check failed")
            ensureActive()
            if (!partial.renameTo(destination)) throw IOException("Could not store verified audio")
        } finally {
            connection.disconnect()
            partial.delete()
        }
    }
}
