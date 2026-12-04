package org.erthi.quran

import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.erthi.quran.audio.PlaybackPhase
import org.erthi.quran.audio.RecitationPlayer
import org.erthi.quran.audio.RecitationStorage
import org.erthi.quran.audio.licensedRecordings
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

    private fun await(timeout: Long, condition: () -> Boolean) {
        val deadline = android.os.SystemClock.elapsedRealtime() + timeout
        while (!condition() && android.os.SystemClock.elapsedRealtime() < deadline) Thread.sleep(80)
        assertTrue("Expected an Android media state within " + timeout + " ms.", condition())
    }
}
