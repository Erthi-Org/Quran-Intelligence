package org.erthi.quran

import android.content.Context
import android.net.TrafficStats
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.sin
import org.erthi.quran.audio.PlaybackPhase
import org.erthi.quran.audio.RecitationPlayer
import org.erthi.quran.audio.licensedRecordings
import org.erthi.quran.core.AudioFile
import org.erthi.quran.core.AyahRef
import org.erthi.quran.core.AyahTiming
import org.erthi.quran.core.ListeningMode
import org.erthi.quran.core.RecitationChapter
import org.erthi.quran.core.ReciterRecording
import org.erthi.quran.core.RecordingPermission
import org.erthi.quran.core.Surah
import org.erthi.quran.core.VerifiedCorpus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class RecitationFlowTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val testing get() = InstrumentationRegistry.getInstrumentation()

    @Test fun catalogueMatchesTheInstalledCorpusAndBrowsingIsLocal() {
        val context = testing.targetContext
        val corpus = VerifiedCorpus.load(
            corpusAsset(context, "source.properties"), corpusAsset(context, "surahs.tsv"),
            corpusAsset(context, "verses.txt"),
        )
        for (recording in licensedRecordings) for (chapter in recording.chapters.values) {
            val surah = corpus.surahs.single { it.id == chapter.surah }
            assertEquals(surah.verseCount, chapter.verseCount)
            if (chapter.full != null) {
                val plan = recording.plan(surah, AyahRef(surah.id, 1), ListeningMode.SURAH)
                assertNotNull(plan)
                if (chapter.timings.isNotEmpty()) {
                    assertEquals(AyahRef(surah.id, 1), plan!!.tracks.first().reference)
                    assertEquals(AyahRef(surah.id, surah.verseCount), plan.tracks.last().reference)
                }
            }
            chapter.verses.keys.forEach { assertNotNull(recording.plan(surah, AyahRef(surah.id, it), ListeningMode.AYAH)) }
        }
        val uid = context.applicationInfo.uid
        val rx = TrafficStats.getUidRxBytes(uid)
        val tx = TrafficStats.getUidTxBytes(uid)
        compose.waitUntil(150_000) { compose.onAllNodesWithText("٦٢٣٦").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("استكشاف").performClick()
        compose.onNodeWithText("الفاتحة").performClick()
        compose.onNodeWithContentDescription("خيارات تلاوة الآية ١").performClick()
        compose.onNodeWithText("اختر القارئ").performClick()
        compose.onNodeWithText("عاقب عزيز · مجود").performClick()
        compose.onNodeWithText("استمع لهذه الآية").assertIsDisplayed()
        compose.onNodeWithText("إغلاق").performClick()
        compose.activityRule.scenario.recreate()
        compose.waitUntil(40_000) {
            compose.onAllNodesWithText("الآية ١").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription("خيارات تلاوة الآية ١").performClick()
        compose.onNodeWithText("عاقب عزيز · مجود").assertIsDisplayed()
        if (rx >= 0 && tx >= 0) {
            assertEquals(rx, TrafficStats.getUidRxBytes(uid))
            assertEquals(tx, TrafficStats.getUidTxBytes(uid))
        }
    }

    @Test fun bundledLicensedAyahAndCompleteSurahPlayInTheReader() {
        compose.waitUntil(150_000) { compose.onAllNodesWithText("٦٢٣٦").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("استكشاف").performClick()
        compose.onNodeWithText("الفاتحة").performClick()
        compose.onNodeWithContentDescription("خيارات تلاوة الآية ١").performClick()
        compose.onNodeWithText("اختر القارئ").performClick()
        compose.onNodeWithText("عاقب عزيز · مجود").performClick()
        compose.onNodeWithText("استمع لهذه الآية").performClick()
        compose.waitUntil(20_000) { compose.onAllNodesWithText("التلاوة قيد التشغيل").fetchSemanticsNodes().isNotEmpty() }
        compose.waitUntil(40_000) { compose.onAllNodesWithText("انتهت التلاوة").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithContentDescription("إيقاف التلاوة").performClick()
        compose.onNodeWithContentDescription("خيارات تلاوة الآية ١").performClick()
        compose.onNodeWithTag("recitation-SURAH").performClick()
        compose.waitUntil(20_000) { compose.onAllNodesWithText("التلاوة قيد التشغيل").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithContentDescription("إيقاف التلاوة مؤقتًا").performClick()
        compose.onNodeWithText("التلاوة متوقفة مؤقتًا").assertIsDisplayed()
        compose.onNodeWithContentDescription("إيقاف التلاوة").performClick()
    }

    @Test fun mediaPlayerDecodesLocalAudioAndTransitionsAcrossTimedAyahs() {
        val context = testing.targetContext
        val file = File.createTempFile("audio-qa", ".wav", context.cacheDir)
        makeTone(file)
        val recording = recording()
        val surah = Surah(1, "اختبار", 2)
        val player = RecitationPlayer(context) { file.takeIf(File::isFile) }
        try {
            val single = recording.plan(surah, AyahRef(1, 1), ListeningMode.AYAH)!!
            testing.runOnMainSync { player.play(single) }
            compose.waitUntil(15_000) { player.playback.value?.phase == PlaybackPhase.PLAYING }
            compose.waitUntil(15_000) { player.playback.value?.phase == PlaybackPhase.FINISHED }
            assertEquals(AyahRef(1, 1), player.playback.value?.track?.reference)

            val whole = recording.plan(surah, AyahRef(1, 1), ListeningMode.SURAH)!!
            testing.runOnMainSync { player.play(whole) }
            compose.waitUntil(15_000) { player.playback.value?.track?.reference == AyahRef(1, 2) }
            testing.runOnMainSync { player.pause() }
            assertEquals(PlaybackPhase.PAUSED, player.playback.value?.phase)
            testing.runOnMainSync { player.resume() }
            compose.waitUntil(15_000) { player.playback.value?.phase == PlaybackPhase.PLAYING }

            val last = recording.plan(surah, AyahRef(1, 2), ListeningMode.FROM_AYAH)!!
            testing.runOnMainSync {
                player.play(whole)
                player.play(last)
            }
            compose.waitUntil(15_000) { player.playback.value?.phase == PlaybackPhase.PLAYING }
            assertEquals(AyahRef(1, 2), player.playback.value?.track?.reference)
            testing.runOnMainSync { player.stop() }
            assertNull(player.playback.value)
        } finally {
            testing.runOnMainSync { player.close() }
            file.delete()
        }
    }

    @Test fun lowStorageRejectsDownloadBeforeOpeningNetwork() = kotlinx.coroutines.runBlocking {
        val instrumentation = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()
        val recording = licensedRecordings.first { it.id == "aaqib-azeez-murattal" }
        val audio = requireNotNull(recording.chapters.getValue(112).full)
        val context = object : android.content.ContextWrapper(instrumentation.targetContext) {
            override fun getFilesDir() = java.io.File(cacheDir, "recitation-low-space")
        }
        val storage = org.erthi.quran.audio.RecitationStorage(context, this, availableSpace = { 0L })
        val error = runCatching { storage.store(audio) }.exceptionOrNull()
        assertTrue(error is org.erthi.quran.audio.DownloadSpaceException)
        assertNull(storage.localFile(audio))
    }

    @Test fun unavailableMediaStaysOnTheSameAyahAfterRetry() {
        val player = RecitationPlayer(testing.targetContext) { null }
        try {
            val ref = AyahRef(1, 2)
            val plan = recording().plan(Surah(1, "اختبار", 2), ref, ListeningMode.AYAH)!!
            testing.runOnMainSync { player.play(plan) }
            compose.waitUntil(10_000) { player.playback.value?.phase == PlaybackPhase.FAILED }
            testing.runOnMainSync { player.resume() }
            compose.waitUntil(10_000) { player.playback.value?.phase == PlaybackPhase.FAILED }
            assertEquals(ref, player.playback.value?.track?.reference)
        } finally {
            testing.runOnMainSync { player.close() }
        }
    }

    private fun recording() = ReciterRecording(
        "qa", "QA tone", "test", "test",
        mapOf(1 to RecitationChapter(
            1, 2, full = AudioFile("https://invalid.example/tone.wav"),
            rights = RecordingPermission("QA", "test", "test", "test", false),
            timings = listOf(AyahTiming(0, 1_450), AyahTiming(1_600, 3_750)),
        )),
    )

    private fun corpusAsset(context: Context, path: String) =
        context.assets.open("corpus/$path").use { it.readBytes() }

    private fun makeTone(file: File) {
        val rate = 16_000
        val samples = rate * 4
        val bytes = samples * 2
        val wav = ByteBuffer.allocate(bytes + 44).order(ByteOrder.LITTLE_ENDIAN)
        wav.put("RIFF".toByteArray()).putInt(bytes + 36).put("WAVEfmt ".toByteArray())
        wav.putInt(16).putShort(1).putShort(1).putInt(rate).putInt(rate * 2).putShort(2).putShort(16)
        wav.put("data".toByteArray()).putInt(bytes)
        repeat(samples) { wav.putShort((1_000 * sin(2 * PI * 440 * it / rate)).toInt().toShort()) }
        file.writeBytes(wav.array())
        assertTrue(file.length() > 44)
    }
}
