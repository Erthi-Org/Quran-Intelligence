package org.erthi.quran

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.platform.app.InstrumentationRegistry
import org.erthi.quran.audio.approvedAudioUrl
import org.erthi.quran.audio.foundationRecordings
import org.erthi.quran.core.AyahRef
import org.erthi.quran.core.ListeningMode
import org.erthi.quran.core.VerifiedCorpus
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
    }

    @Test fun openingTheCatalogAndChoosingAReaderDoNotStartRemotePlayback() {
        compose.waitUntil(150_000) { compose.onAllNodesWithText("سورة الفاتحة").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("سورة الفاتحة").performClick()
        compose.onNodeWithText("استمع للسورة كاملة").performClick()
        compose.onNodeWithText("تغيير القارئ").performScrollTo().performClick()
        compose.onNodeWithText("فارس عباد · تلاوة كاملة").performScrollTo().performClick()
        compose.onNodeWithTag("recitation-SURAH").assertIsNotEnabled()
        assertTrue(compose.onAllNodesWithText("جارٍ تجهيز التلاوة").fetchSemanticsNodes().isEmpty())
        compose.onNodeWithTag("foundation-consent").performScrollTo().performClick()
        compose.onNodeWithTag("recitation-SURAH").assertIsEnabled()
        assertTrue(compose.onAllNodesWithText("جارٍ تجهيز التلاوة").fetchSemanticsNodes().isEmpty())
        compose.onNodeWithText("إغلاق").performClick()
        assertTrue(compose.onAllNodesWithText("جارٍ تجهيز التلاوة").fetchSemanticsNodes().isEmpty())
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as ErthiApplication
        kotlinx.coroutines.runBlocking { app.settings.clear() }
    }
}
