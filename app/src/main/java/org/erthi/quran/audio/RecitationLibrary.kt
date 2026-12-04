package org.erthi.quran.audio

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.os.PersistableBundle
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.erthi.quran.ErthiApplication
import org.erthi.quran.core.AudioFile
import org.erthi.quran.core.ReciterRecording

internal enum class LibraryPhase { IDLE, WAITING, DOWNLOADING, PAUSED, RETRY, SPACE, COMPLETE }

internal data class LibraryProgress(
    val completed: Int, val total: Int, val bytes: Long, val size: Long, val phase: LibraryPhase,
)

internal fun offlineChapters(recording: ReciterRecording): Map<Int, AudioFile> =
    recording.chapters.mapNotNull { (id, chapter) ->
        val file = chapter.full
        if (chapter.rights.allowsDownload && file?.sha256 != null && (file.size ?: 0) > 0) id to file else null
    }.toMap()

internal class RecitationLibrary(private val context: Context, val storage: RecitationStorage) {
    private val scheduler = context.getSystemService(JobScheduler::class.java)
    private val preferences = context.getSharedPreferences("recitation_library", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val current = MutableStateFlow<Map<String, LibraryProgress>>(emptyMap())
    val progress = current.asStateFlow()
    private val cellular = MutableStateFlow(preferences.getBoolean("cellular", false))
    val allowCellular = cellular.asStateFlow()

    fun restoreQueuedWork() {
        licensedRecordings.forEach { recording ->
            publish(recording)
            if (queued(recording.id) && scheduler.getPendingJob(jobId(recording.id)) == null) schedule(recording.id)
        }
    }

    fun setCellular(enabled: Boolean) {
        cellular.value = enabled
        preferences.edit().putBoolean("cellular", enabled).apply()
        licensedRecordings.filter { queued(it.id) }.forEach {
            scheduler.cancel(jobId(it.id))
            schedule(it.id)
        }
    }

    fun start(recording: ReciterRecording, first: Int) {
        if (offlineChapters(recording).isEmpty() || queued(recording.id)) return
        preferences.edit().putString(recording.id, LibraryPhase.WAITING.name).putInt("first:${recording.id}", first).apply()
        schedule(recording.id)
    }

    fun pause(recording: ReciterRecording) = stop(recording, LibraryPhase.PAUSED)
    fun cancel(recording: ReciterRecording) = remove(recording, deleteCompleted = false)
    fun delete(recording: ReciterRecording) = remove(recording, deleteCompleted = true)

    private fun remove(recording: ReciterRecording, deleteCompleted: Boolean) {
        stop(recording, LibraryPhase.IDLE)
        scope.launch {
            storage.removeLibraryFiles(offlineChapters(recording).values.filterNot(::isBundledRecording), deleteCompleted)
            publish(recording)
        }
    }

    private fun stop(recording: ReciterRecording, phase: LibraryPhase) {
        preferences.edit().putString(recording.id, phase.name).apply()
        scheduler.cancel(jobId(recording.id))
        publish(recording, phase)
    }

    fun queued(id: String): Boolean = phase(id) in listOf(LibraryPhase.WAITING, LibraryPhase.DOWNLOADING, LibraryPhase.RETRY)

    private fun phase(id: String) = preferences.getString(id, null)
        ?.let { stored -> LibraryPhase.entries.firstOrNull { it.name == stored } } ?: LibraryPhase.IDLE

    private fun jobId(id: String) = 100 + licensedRecordings.indexOfFirst { it.id == id }.also { require(it >= 0) }

    private fun schedule(id: String) {
        val recording = licensedRecordings.first { it.id == id }
        val builder = JobInfo.Builder(jobId(id), ComponentName(context, RecitationJob::class.java))
            .setPersisted(true)
            .setExtras(PersistableBundle().apply { putString("recording", id) })
            .setBackoffCriteria(15_000L, JobInfo.BACKOFF_POLICY_EXPONENTIAL)
        if (!cellular.value && Build.VERSION.SDK_INT >= 28) {
            builder.setRequiredNetwork(NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build())
        } else {
            builder.setRequiredNetworkType(if (cellular.value) JobInfo.NETWORK_TYPE_ANY else JobInfo.NETWORK_TYPE_UNMETERED)
        }
        val accepted = scheduler.schedule(builder.build()) == JobScheduler.RESULT_SUCCESS
        if (!accepted) preferences.edit().putString(id, LibraryPhase.PAUSED.name).apply()
        publish(recording, if (accepted) LibraryPhase.WAITING else LibraryPhase.PAUSED)
    }

    private fun publish(recording: ReciterRecording, phase: LibraryPhase = phase(recording.id)) {
        val files = offlineChapters(recording).values.distinct()
        if (files.isEmpty()) return
        val done = files.filter { isBundledRecording(it) || storage.localFile(it) != null }
        val size = files.sumOf { it.size ?: 0 }
        val bytes = done.sumOf { it.size ?: 0 } + files.filterNot(done::contains).sumOf(storage::partialSize)
        current.value = current.value + (recording.id to LibraryProgress(done.size, files.size,
            bytes.coerceAtMost(size), size, if (done.size == files.size) LibraryPhase.COMPLETE else phase))
    }

    suspend fun download(id: String, params: JobParameters): Boolean {
        val recording = licensedRecordings.firstOrNull { it.id == id } ?: return false
        if (!queued(id)) return false
        val network = if (Build.VERSION.SDK_INT >= 28) params.network else null
        val manager = context.getSystemService(ConnectivityManager::class.java)
        val active = network ?: manager.activeNetwork
        if (!cellular.value && manager.getNetworkCapabilities(active)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) != true) {
            publish(recording, LibraryPhase.WAITING)
            return true
        }
        val first = preferences.getInt("first:$id", 0)
        val files = offlineChapters(recording).entries.sortedBy { if (it.key == first) 0 else it.key }
        return try {
            publish(recording, LibraryPhase.DOWNLOADING)
            files.filterNot { isBundledRecording(it.value) }.forEach { (_, audio) ->
                storage.store(audio, network) {
                    // The job coroutine owns transitions; update the UI from its main dispatcher.
                    android.os.Handler(context.mainLooper).post {
                        if (queued(id)) publish(recording, LibraryPhase.DOWNLOADING)
                    }
                }
                publish(recording, LibraryPhase.DOWNLOADING)
            }
            preferences.edit().putString(id, LibraryPhase.COMPLETE.name).apply()
            publish(recording)
            false
        } catch (cancel: CancellationException) {
            if (queued(id)) publish(recording, LibraryPhase.WAITING)
            throw cancel
        } catch (_: DownloadSpaceException) {
            preferences.edit().putString(id, LibraryPhase.SPACE.name).apply()
            publish(recording)
            false
        } catch (_: IOException) {
            publish(recording, LibraryPhase.RETRY)
            true
        }
    }
}

class RecitationJob : JobService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val jobs = mutableMapOf<Int, Job>()

    override fun onStartJob(params: JobParameters): Boolean {
        val id = params.extras.getString("recording") ?: return false
        val library = (application as ErthiApplication).recitationLibrary
        jobs[params.jobId] = scope.launch {
            // Yield once so even an already-complete file is finished after onStartJob returns.
            kotlinx.coroutines.yield()
            val retry = library.download(id, params)
            jobs.remove(params.jobId)
            jobFinished(params, retry)
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        jobs.remove(params.jobId)?.cancel()
        val id = params.extras.getString("recording") ?: return false
        return (application as ErthiApplication).recitationLibrary.queued(id)
    }
}
