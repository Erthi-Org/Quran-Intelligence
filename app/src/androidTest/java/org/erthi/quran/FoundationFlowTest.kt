package org.erthi.quran

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.platform.app.InstrumentationRegistry
import org.erthi.quran.audio.applyFoundationTimings
import org.erthi.quran.audio.approvedAudioUrl
import org.erthi.quran.audio.foundationRecordings
import org.erthi.quran.audio.offlineChapters
import org.erthi.quran.audio.licensedRecordings
import org.erthi.quran.core.AyahRef
import org.erthi.quran.core.ListeningMode
import org.erthi.quran.core.VerifiedCorpus
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class FoundationFlowTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun approvedRecordingsCoverEveryChapterAndRespectVerseCapabilities() {
        val assets = InstrumentationRegistry.getInstrumentation().targetContext.assets
        fun asset(name: String) = assets.open("corpus/$name").use { it.readBytes() }
        val surahs = VerifiedCorpus.load(asset("source.properties"), asset("surahs.tsv"), asset("verses.txt")).surahs
        val recordings = foundationRecordings(surahs)
        assertEquals(5, recordings.size)
        assertTrue(recordings.all { offlineChapters(it).isEmpty() })
        assertEquals(setOf(1, 112), offlineChapters(licensedRecordings.first { it.id == "aaqib-azeez-murattal" }).keys)
        recordings.forEach { recording ->
            assertEquals(surahs.map { it.id }.toSet(), recording.chapters.keys)
            surahs.forEach { surah ->
                val first = AyahRef(surah.id, 1)
                val last = AyahRef(surah.id, surah.verseCount)
                val chapter = recording.chapters.getValue(surah.id)
                val complete = requireNotNull(recording.plan(surah, first, ListeningMode.SURAH))
                assertEquals(false, chapter.rights.allowsDownload)
                complete.tracks.forEach { assertEquals("https", approvedAudioUrl(it.audio.url).scheme) }
                if (recording.id == "qf-tablawi") {
                    assertEquals(surah.verseCount, complete.tracks.size)
                    assertEquals(first, complete.tracks.first().reference)
                    assertEquals(last, complete.tracks.last().reference)
                    assertNotNull(recording.plan(surah, last, ListeningMode.AYAH))
                    assertEquals(last, recording.plan(surah, last, ListeningMode.FROM_AYAH)?.tracks?.single()?.reference)
                } else {
                    assertEquals(1, complete.tracks.size)
                    assertNull(recording.plan(surah, last, ListeningMode.AYAH))
                    assertNull(recording.plan(surah, last, ListeningMode.FROM_AYAH))
                }
            }
        }
        assertThrows(IllegalArgumentException::class.java) {
            approvedAudioUrl("https://download.quranicaudio.com/quran/unapproved/001.mp3")
        }
        val first = surahs.first()
        val fares = recordings.first()
        val url = requireNotNull(fares.chapters.getValue(first.id).full).url
        val timings = JSONArray().apply {
            (1..first.verseCount).forEach { verse ->
                put(JSONObject().put("verse_key", "1:$verse")
                    .put("timestamp_from", (verse - 1) * 2000).put("timestamp_to", verse * 2000))
            }
        }
        val audio = JSONObject().put("chapter_id", 1).put("audio_url", url).put("timestamps", timings)
        val metadata = JSONObject().put("audio_file", audio)
        val timed = applyFoundationTimings(fares, first, metadata.toString())
        assertEquals(2000, timed.plan(first, AyahRef(1, 2), ListeningMode.AYAH)?.tracks?.single()?.startMs)
        audio.put("audio_url", "https://download.quranicaudio.com/quran/fares/002.mp3")
        assertThrows(IllegalArgumentException::class.java) { applyFoundationTimings(fares, first, metadata.toString()) }
        audio.put("audio_url", url)
        timings.getJSONObject(6).put("verse_key", "1:8")
        assertThrows(IllegalArgumentException::class.java) { applyFoundationTimings(fares, first, metadata.toString()) }
    }

    @Test fun openingTheCatalogAndChoosingAReaderDoNotStartRemotePlayback() {
        compose.waitUntil(150_000) { compose.onAllNodesWithText("سورة الفاتحة").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("سورة الفاتحة").performClick()
        compose.onNodeWithContentDescription("خيارات تلاوة الآية ١").performScrollTo().performClick()
        compose.onNodeWithText("اختر القارئ").performScrollTo().performClick()
        compose.onNodeWithText("فارس عباد · تلاوة كاملة").performScrollTo().performClick()
        compose.onNodeWithTag("recitation-SURAH").assertIsNotEnabled()
        compose.onNodeWithTag("foundation-timing").assertIsNotEnabled()
        assertTrue(compose.onAllNodesWithText("جارٍ تجهيز التلاوة").fetchSemanticsNodes().isEmpty())
        compose.onNodeWithTag("foundation-consent").performScrollTo().performClick()
        compose.onNodeWithTag("recitation-SURAH").assertIsEnabled()
        compose.onNodeWithTag("foundation-timing").assertIsEnabled()
        compose.onNodeWithTag("recitation-AYAH").assertIsNotEnabled()
        assertTrue(compose.onAllNodesWithText("جارٍ تجهيز التلاوة").fetchSemanticsNodes().isEmpty())
        compose.onNodeWithText("إغلاق").performClick()
        assertTrue(compose.onAllNodesWithText("جارٍ تجهيز التلاوة").fetchSemanticsNodes().isEmpty())
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as ErthiApplication
        kotlinx.coroutines.runBlocking { app.settings.clear() }
    }
}
