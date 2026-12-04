package org.erthi.quran.audio

import android.content.Context
import android.net.Network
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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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

internal class RecitationStorage(
    context: Context, private val scope: CoroutineScope,
    private val availableSpace: (File) -> Long = File::getUsableSpace,
) {
    private val directory = File(context.filesDir, "recitations")
    private val mutableStatus = MutableStateFlow<DownloadStatus?>(null)
    val status = mutableStatus.asStateFlow()
    private var activeJob: Job? = null
    private val transfers = Mutex()

    fun localFile(audio: AudioFile): File? = target(audio)?.takeIf { it.isFile && it.length() == audio.size }

    fun start(audio: AudioFile) {
        if (target(audio) == null) return
        if (activeJob?.isActive == true || localFile(audio) != null) return
        mutableStatus.value = DownloadStatus(audio, progress = 0)
        activeJob = scope.launch {
            try {
                store(audio) { bytes ->
                    val percent = (100 * bytes / requireNotNull(audio.size)).toInt().coerceAtMost(99)
                    mutableStatus.value = DownloadStatus(audio, progress = percent)
                }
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

    internal suspend fun removeLibraryFiles(files: Collection<AudioFile>, deleteCompleted: Boolean) {
        transfers.withLock {
            withContext(Dispatchers.IO) {
                files.forEach { audio ->
                    target(audio)?.let {
                        File(it.parentFile, it.name + ".part").delete()
                        if (deleteCompleted) it.delete()
                    }
                }
            }
        }
    }

    internal fun partialSize(audio: AudioFile): Long =
        target(audio)?.let { File(it.parentFile, it.name + ".part").length() } ?: 0

    internal suspend fun store(audio: AudioFile, network: Network? = null, onProgress: (Long) -> Unit = {}) {
        transfers.withLock {
            if (localFile(audio) != null) return
            fetch(audio, requireNotNull(target(audio)), network, onProgress)
        }
    }

    private suspend fun fetch(
        audio: AudioFile, destination: File, network: Network?, onProgress: (Long) -> Unit,
    ) = withContext(Dispatchers.IO) {
        val expected = requireNotNull(audio.size)
        val url = approvedAudioUrl(audio.url)
        require(url.host == "upload.wikimedia.org")
        if (!directory.isDirectory && !directory.mkdirs() && !directory.isDirectory) throw IOException("Audio directory unavailable")
        val partial = File(destination.parentFile, destination.name + ".part")
        var bytes = partial.length()
        if (bytes >= expected || audio.entityTag == null) {
            partial.delete()
            bytes = 0
        }
        if (availableSpace(directory) < expected - bytes + 1_048_576L) throw DownloadSpaceException()
        val connection = (network?.openConnection(url.toURL()) ?: url.toURL().openConnection()) as HttpsURLConnection
        try {
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 12_000
            connection.readTimeout = 12_000
            connection.setRequestProperty("User-Agent", "ErthiAyat/0.1 (https://github.com/Erthi-Org/Quran-Intelligence)")
            connection.setRequestProperty("Accept-Encoding", "identity")
            audio.entityTag?.let { connection.setRequestProperty("If-Match", it) }
            if (bytes > 0) connection.setRequestProperty("Range", "bytes=$bytes-")
            when (connection.responseCode) {
                200 -> bytes = 0
                206 -> {
                    val range = connection.getHeaderField("Content-Range")
                    if (bytes == 0L || range != "bytes $bytes-${expected - 1}/$expected") {
                        partial.delete()
                        throw IOException("Unexpected audio range")
                    }
                }
                412, 416 -> {
                    partial.delete()
                    throw IOException("Audio revision changed")
                }
                else -> throw IOException("Audio server rejected request")
            }
            var lastPercent = -1L
            connection.inputStream.use { input ->
                java.io.FileOutputStream(partial, bytes > 0).use { output ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    while (true) {
                        ensureActive()
                        val count = input.read(buffer)
                        if (count < 0) break
                        bytes += count
                        if (bytes > expected) {
                            partial.delete()
                            throw IOException("Unexpected audio size")
                        }
                        output.write(buffer, 0, count)
                        val percent = 100 * bytes / expected
                        if (lastPercent != percent) {
                            lastPercent = percent
                            onProgress(bytes)
                        }
                    }
                }
            }
            if (bytes != expected) throw IOException("Incomplete audio")
            val digest = MessageDigest.getInstance("SHA-256")
            partial.inputStream().use { input ->
                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                while (true) {
                    ensureActive()
                    val count = input.read(buffer)
                    if (count < 0) break
                    digest.update(buffer, 0, count)
                }
            }
            if (digest.digest().joinToString("") { "%02x".format(it) } != audio.sha256) {
                partial.delete()
                throw IOException("Audio integrity check failed")
            }
            ensureActive()
            if (!partial.renameTo(destination)) throw IOException("Could not store verified audio")
        } finally {
            connection.disconnect()
        }
    }
}

internal class DownloadSpaceException : IOException()
