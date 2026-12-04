package org.erthi.quran.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RecitationTest {
    private val source = RecordingPermission("QA", "test", "test", "test", false)
    private val clip = AudioFile("test")
    private val surah = Surah(1, "الفاتحة", 7)

    @Test fun aCompleteChapterDoesNotInventVerseTiming() {
        val recording = recording(RecitationChapter(1, 7, full = clip, rights = source))
        assertNull(recording.plan(surah, AyahRef(1, 4), ListeningMode.AYAH))
        assertNull(recording.plan(surah, AyahRef(1, 4), ListeningMode.FROM_AYAH))
        val tracks = recording.plan(surah, AyahRef(1, 4), ListeningMode.SURAH)!!.tracks
        assertEquals(listOf(ListeningTrack(null, clip)), tracks)
    }

    @Test fun isolatedFilesDoNotSkipMissingVersesOrClaimACompleteChapter() {
        val recording = recording(RecitationChapter(1, 7, verses = mapOf(3 to clip, 7 to clip), rights = source))
        assertEquals(AyahRef(1, 7), recording.plan(surah, AyahRef(1, 7), ListeningMode.AYAH)!!.tracks.single().reference)
        assertNull(recording.plan(surah, AyahRef(1, 3), ListeningMode.FROM_AYAH))
        assertNull(recording.plan(surah, AyahRef(1, 1), ListeningMode.SURAH))
        assertNull(recording.plan(surah.copy(verseCount = 6), AyahRef(1, 3), ListeningMode.AYAH))
    }

    @Test fun timedChapterUsesThePublishedFirstAndLastReferences() {
        val timings = (1..7).map { AyahTiming(it * 100, it * 100 + 90) }
        val recording = recording(RecitationChapter(1, 7, full = clip, rights = source, timings = timings))
        val complete = recording.plan(surah, AyahRef(1, 5), ListeningMode.SURAH)!!.tracks
        assertEquals(AyahRef(1, 1), complete.first().reference)
        assertEquals(0, complete.first().startMs)
        assertEquals(AyahRef(1, 7), complete.last().reference)
        assertNull(complete.last().endMs)
        val suffix = recording.plan(surah, AyahRef(1, 5), ListeningMode.FROM_AYAH)!!.tracks
        assertEquals(listOf(5, 6, 7), suffix.map { it.reference?.verse })
        assertEquals(500, suffix.first().startMs)
        assertEquals(600, suffix.first().endMs)
        val last = recording.plan(surah, AyahRef(1, 7), ListeningMode.AYAH)!!.tracks.single()
        assertEquals(790, last.endMs)
    }

    private fun recording(chapter: RecitationChapter) =
        ReciterRecording("qa", "QA", "Hafs", "test", mapOf(chapter.surah to chapter))
}
