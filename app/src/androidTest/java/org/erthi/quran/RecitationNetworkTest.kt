package org.erthi.quran

import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.erthi.quran.audio.LibraryPhase
import org.erthi.quran.audio.PlaybackPhase
import org.erthi.quran.audio.RecitationPlayer
import org.erthi.quran.audio.RecitationStorage
import org.erthi.quran.audio.fetchFoundationTimings
import org.erthi.quran.audio.foundationRecordings
import org.erthi.quran.audio.licensedRecordings
import org.erthi.quran.audio.approvedAudioUrl
import org.erthi.quran.core.AyahRef
import org.erthi.quran.core.ListeningMode
import org.erthi.quran.core.Surah
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

class RecitationNetworkTest {
    @Test fun licensedAudioStreamsAndDownloadsOnAndroid() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("erthiLiveAudio") == "1")
        val test = InstrumentationRegistry.getInstrumentation()
        val context = test.targetContext
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        val storage = RecitationStorage(context, scope)
        val player = RecitationPlayer(context, downloaded = storage::localFile)
        val recording = licensedRecordings.single { it.id == "aaqib-azeez-mujawwad" }
        val chapter = Surah(1, "الفاتحة", 7)
        val first = AyahRef(1, 1)
        val file = recording.chapters.getValue(1).full!!
        try {
            test.runOnMainSync {
                player.play(recording.plan(chapter, first, ListeningMode.AYAH)!!)
            }
            await(40_000) { player.playback.value?.phase == PlaybackPhase.PLAYING }
            assertEquals(first, player.playback.value?.track?.reference)
            await(20_000) { player.playback.value?.phase == PlaybackPhase.FINISHED }
            test.runOnMainSync { storage.start(file) }
            await(80_000) { storage.localFile(file) != null || storage.status.value?.failed == true }
            assertNotNull(storage.localFile(file))
            assertEquals(file.size, storage.localFile(file)?.length())
            test.runOnMainSync {
                player.play(recording.plan(chapter, AyahRef(1, 7), ListeningMode.FROM_AYAH)!!)
            }
            await(20_000) { player.playback.value?.phase == PlaybackPhase.PLAYING }
            assertEquals(AyahRef(1, 7), player.playback.value?.track?.reference)
            test.runOnMainSync {
                player.stop()
                storage.delete(file)
            }
            await(10_000) { storage.localFile(file) == null }
        } finally {
            test.runOnMainSync {
                player.close()
                scope.cancel()
            }
        }
    }

    @Test fun authorizedLibraryDownloadsAllSurahsAndKeepsVerifiedFiles() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("erthiLiveAudio") == "1")
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val app = instrumentation.targetContext.applicationContext as ErthiApplication
        val library = app.recitationLibrary
        val recording = licensedRecordings.first { it.id == "aaqib-azeez-murattal" }
        val previous = library.allowCellular.value
        try {
            val partial = requireNotNull(recording.chapters.getValue(112).full)
            val connection = approvedAudioUrl(partial.url).toURL().openConnection() as javax.net.ssl.HttpsURLConnection
            try {
                connection.instanceFollowRedirects = false
                connection.connectTimeout = 10_000
                connection.readTimeout = 10_000
                connection.setRequestProperty("User-Agent", "ErthiAyat/0.1 (https://github.com/Erthi-Org/Quran-Intelligence)")
                connection.setRequestProperty("Range", "bytes=0-8191")
                partial.entityTag?.let { connection.setRequestProperty("If-Match", it) }
                assertEquals(206, connection.responseCode)
                val bytes = connection.inputStream.use { it.readBytes() }
                assertEquals(8192, bytes.size)
                val directory = java.io.File(app.filesDir, "recitations").apply { mkdirs() }
                java.io.File(directory, "${partial.sha256}.mp3.part").writeBytes(bytes)
            } finally {
                connection.disconnect()
            }
            instrumentation.runOnMainSync {
                library.setCellular(true)
                library.start(recording, 112)
                library.start(recording, 112)
                library.pause(recording)
            }
            assertEquals(LibraryPhase.PAUSED, library.progress.value[recording.id]?.phase)
            assertEquals(8192L, library.storage.partialSize(partial))
            instrumentation.runOnMainSync { library.start(recording, 112) }
            android.os.ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand(
                "cmd jobscheduler run -f org.erthi.quran 100",
            )).bufferedReader().use { println(it.readText()) }
            await(90_000) { library.progress.value[recording.id]?.phase == LibraryPhase.COMPLETE }
            assertEquals(2, library.progress.value[recording.id]?.completed)
            recording.chapters.values.mapNotNull { it.full }.forEach { audio ->
                assertEquals(audio.size, library.storage.localFile(audio)?.length())
            }
            instrumentation.runOnMainSync { library.pause(recording) }
            assertEquals(2, library.progress.value[recording.id]?.completed)
        } finally {
            instrumentation.runOnMainSync {
                library.delete(recording)
                library.setCellular(previous)
            }
        }
    }

    @Test fun foundationStreamsOverHttpsOnAndroid() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("erthiLiveAudio") == "1")
        val test = InstrumentationRegistry.getInstrumentation()
        val player = RecitationPlayer(test.targetContext, downloaded = { null })
        val chapter = Surah(1, "الفاتحة", 7)
        val reference = AyahRef(1, 6)
        try {
            ActivityScenario.launch(MainActivity::class.java).use {
                val failures = mutableListOf<String>()
                foundationRecordings(listOf(chapter)).forEach { recording ->
                    val single = recording.id == "qf-tablawi"
                    val mode = if (single) ListeningMode.FROM_AYAH else ListeningMode.SURAH
                    test.runOnMainSync { player.play(requireNotNull(recording.plan(chapter, reference, mode))) }
                    await(30_000) {
                        player.playback.value?.phase in setOf(PlaybackPhase.PLAYING, PlaybackPhase.FAILED)
                    }
                    if (player.playback.value?.phase == PlaybackPhase.PLAYING) {
                        if (single) {
                            assertEquals(reference, player.playback.value?.track?.reference)
                            await(30_000) { player.playback.value?.track?.reference == AyahRef(1, 7) }
                        } else {
                            test.runOnMainSync { player.stop() }
                            val timed = fetchFoundationTimings(recording, chapter)
                            val clipRef = if (recording.id == "qf-minshawi") AyahRef(1, 7) else reference
                            val clip = requireNotNull(timed.plan(chapter, clipRef, ListeningMode.AYAH))
                            val from = requireNotNull(timed.plan(chapter, reference, ListeningMode.FROM_AYAH))
                            assertEquals(clipRef, clip.tracks.single().reference)
                            assertEquals(listOf(reference, AyahRef(1, 7)), from.tracks.map { it.reference })
                            test.runOnMainSync { player.play(clip) }
                            await(30_000) { player.playback.value?.phase == PlaybackPhase.PLAYING }
                            await(20_000) { player.playback.value?.phase == PlaybackPhase.FINISHED }
                        }
                        println("ERTHI_HTTPS_RECITER ${recording.id} playing")
                    } else {
                        failures.add(recording.id)
                        println("ERTHI_HTTPS_RECITER ${recording.id} failed")
                    }
                    test.runOnMainSync { player.stop() }
                }
                assertTrue("Android could not start these remote recordings: $failures", failures.isEmpty())
            }
        } finally {
            test.runOnMainSync { player.close() }
        }
    }

    private fun await(timeout: Long, condition: () -> Boolean) {
        val deadline = android.os.SystemClock.elapsedRealtime() + timeout
        while (!condition() && android.os.SystemClock.elapsedRealtime() < deadline) Thread.sleep(80)
        assertTrue("Expected an Android media state within " + timeout + " ms.", condition())
    }
}
