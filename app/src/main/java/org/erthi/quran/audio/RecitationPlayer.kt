package org.erthi.quran.audio

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.AssetFileDescriptor
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.erthi.quran.core.AudioFile
import org.erthi.quran.core.ListeningPlan

// A published timestamp and Android's decoded MP3 duration can round to different milliseconds.
private const val Mp3EndRoundingMs = 50L

internal enum class PlaybackPhase { LOADING, PLAYING, PAUSED, FINISHED, FAILED }

internal data class Playback(
    val plan: ListeningPlan,
    val index: Int,
    val phase: PlaybackPhase,
    val positionMs: Int = 0,
) {
    val track get() = plan.tracks[index]
}

internal class RecitationPlayer(
    private val context: Context,
    private val bundled: (AudioFile) -> AssetFileDescriptor? = { null },
    private val downloaded: (AudioFile) -> File?,
) : AutoCloseable {
    private val audioManager = context.getSystemService(AudioManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private val attributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()
    private val focusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
        .setAudioAttributes(attributes)
        .setWillPauseWhenDucked(true)
        .setOnAudioFocusChangeListener({ if (it < 0) pause() }, handler)
        .build()
    private val mutablePlayback = MutableStateFlow<Playback?>(null)
    val playback = mutablePlayback.asStateFlow()
    private var player: MediaPlayer? = null
    private var ready = false
    private var hasFocus = false
    private var receiverRegistered = false
    private val boundaryCheck = object : Runnable {
        override fun run() {
            val current = mutablePlayback.value ?: return
            val end = current.track.endMs ?: return
            if (current.phase != PlaybackPhase.PLAYING) return
            val remaining = end - position(current)
            if (remaining <= 0) {
                val nextIndex = current.index + 1
                val next = current.plan.tracks.getOrNull(nextIndex)
                if (next != null && next.audio == current.track.audio && next.startMs == end) {
                    mutablePlayback.value = current.copy(index = nextIndex, positionMs = 0)
                    scheduleBoundary()
                } else finishOrAdvance(current)
            } else handler.postDelayed(this, remaining.toLong().coerceIn(5L, 250L))
        }
    }
    private val preparationTimeout = Runnable { mutablePlayback.value?.let(::fail) }
    private val unplugged = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) pause()
        }
    }

    fun play(plan: ListeningPlan) = load(Playback(plan, 0, PlaybackPhase.LOADING))

    fun pause() {
        val current = mutablePlayback.value ?: return
        if (current.phase != PlaybackPhase.PLAYING && current.phase != PlaybackPhase.LOADING) return
        val position = position(current)
        releasePlayer()
        releaseFocus()
        mutablePlayback.value = current.copy(phase = PlaybackPhase.PAUSED, positionMs = position)
    }

    fun resume() {
        val current = mutablePlayback.value ?: return
        when (current.phase) {
            PlaybackPhase.PAUSED, PlaybackPhase.FAILED -> load(current)
            PlaybackPhase.FINISHED -> play(current.plan)
            else -> Unit
        }
    }

    fun skip(offset: Int) {
        val current = mutablePlayback.value ?: return
        val target = current.index + offset
        if (target in current.plan.tracks.indices) load(current.copy(index = target, positionMs = 0))
    }

    fun stop() {
        releasePlayer()
        releaseFocus()
        mutablePlayback.value = null
    }

    private fun load(request: Playback) {
        releasePlayer()
        val current = request.copy(phase = PlaybackPhase.LOADING)
        mutablePlayback.value = current
        if (!hasFocus) {
            hasFocus = audioManager.requestAudioFocus(focusRequest) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
            if (!hasFocus) {
                fail(current)
                return
            }
        }
        try {
            if (!receiverRegistered) {
                ContextCompat.registerReceiver(
                    context, unplugged, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
                    ContextCompat.RECEIVER_NOT_EXPORTED,
                )
                receiverRegistered = true
            }
            val next = MediaPlayer()
            player = next
            next.setAudioAttributes(attributes)
            next.setOnPreparedListener {
                if (player === next) {
                    val requiredEnd = current.plan.tracks.asSequence()
                        .filter { it.audio == current.track.audio }.mapNotNull { it.endMs }.maxOrNull()
                    val duration = next.duration
                    if (requiredEnd != null && duration > 0 && requiredEnd > duration + Mp3EndRoundingMs) {
                        fail(current)
                        return@setOnPreparedListener
                    }
                    ready = true
                    val startAt = current.positionMs.coerceAtLeast(current.track.startMs)
                    if (startAt > 0) {
                        next.setOnSeekCompleteListener { if (player === next) start(next, current) }
                        runCatching { next.seekTo(startAt.toLong(), MediaPlayer.SEEK_CLOSEST) }
                            .onFailure { fail(current) }
                    } else {
                        start(next, current)
                    }
                }
            }
            next.setOnCompletionListener {
                if (player === next) {
                    val active = mutablePlayback.value ?: current
                    if (active.track.endMs != null &&
                        active.plan.tracks.getOrNull(active.index + 1)?.audio == active.track.audio
                    ) fail(active) else finishOrAdvance(active)
                }
            }
            next.setOnErrorListener { _, _, _ ->
                if (player === next) fail(mutablePlayback.value ?: current)
                true
            }
            next.setOnInfoListener { _, event, _ ->
                val active = mutablePlayback.value
                if (player === next && active != null) when (event) {
                    MediaPlayer.MEDIA_INFO_BUFFERING_START -> {
                        mutablePlayback.value = active.copy(phase = PlaybackPhase.LOADING)
                        handler.removeCallbacks(boundaryCheck)
                        scheduleTimeout()
                    }
                    MediaPlayer.MEDIA_INFO_BUFFERING_END -> {
                        if (ready && next.isPlaying) {
                            handler.removeCallbacks(preparationTimeout)
                            mutablePlayback.value = active.copy(phase = PlaybackPhase.PLAYING)
                            scheduleBoundary()
                        }
                    }
                }
                false
            }
            val audio = current.track.audio
            val local = downloaded(audio)
            val resource = if (local == null) bundled(audio) else null
            if (resource != null) {
                resource.use { next.setDataSource(it) }
            } else if (local != null) {
                next.setDataSource(local.absolutePath)
            } else {
                val uri = approvedAudioUrl(audio.url)
                val headers = buildMap {
                    put("android-allow-cross-domain-redirect", "0")
                    put("User-Agent", "ErthiAyat/0.1 (https://github.com/Erthi-Org/Quran-Intelligence)")
                    audio.entityTag?.let { put("If-Match", it) }
                }
                next.setDataSource(context, Uri.parse(uri.toString()), headers)
            }
            scheduleTimeout()
            next.prepareAsync()
        } catch (_: Exception) {
            fail(current)
        }
    }

    private fun start(media: MediaPlayer, current: Playback) {
        runCatching {
            handler.removeCallbacks(preparationTimeout)
            media.start()
            mutablePlayback.value = current.copy(phase = PlaybackPhase.PLAYING)
            scheduleBoundary()
        }.onFailure { fail(current) }
    }

    private fun finishOrAdvance(current: Playback) {
        val following = current.index + 1
        if (following in current.plan.tracks.indices) {
            load(current.copy(index = following, positionMs = 0))
        } else {
            releasePlayer()
            releaseFocus()
            mutablePlayback.value = current.copy(phase = PlaybackPhase.FINISHED)
        }
    }

    private fun scheduleBoundary() {
        handler.removeCallbacks(boundaryCheck)
        if (mutablePlayback.value?.track?.endMs != null) handler.post(boundaryCheck)
    }

    private fun scheduleTimeout() {
        handler.removeCallbacks(preparationTimeout)
        handler.postDelayed(preparationTimeout, 25_000)
    }

    private fun position(current: Playback): Int =
        if (ready) runCatching { player?.currentPosition ?: current.positionMs }
            .getOrDefault(current.positionMs) else current.positionMs

    private fun fail(current: Playback) {
        val position = position(current)
        releasePlayer()
        releaseFocus()
        mutablePlayback.value = current.copy(phase = PlaybackPhase.FAILED, positionMs = position)
    }

    private fun releasePlayer() {
        handler.removeCallbacks(preparationTimeout)
        handler.removeCallbacks(boundaryCheck)
        ready = false
        val existing = player
        player = null
        existing?.release()
    }

    private fun releaseFocus() {
        if (hasFocus) {
            hasFocus = false
            audioManager.abandonAudioFocusRequest(focusRequest)
        }
        if (receiverRegistered) {
            context.unregisterReceiver(unplugged)
            receiverRegistered = false
        }
    }

    override fun close() = stop()
}
