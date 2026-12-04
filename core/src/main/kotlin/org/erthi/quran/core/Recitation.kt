package org.erthi.quran.core

enum class ListeningMode { AYAH, FROM_AYAH, SURAH }

data class AudioFile(
    val url: String,
    val size: Long? = null,
    val sha256: String? = null,
    val entityTag: String? = null,
)

data class RecordingPermission(
    val publisher: String,
    val evidence: String,
    val licence: String,
    val licenceUrl: String,
    val allowsDownload: Boolean,
)

data class AyahTiming(val startMs: Int, val endMs: Int) {
    init { require(startMs >= 0 && endMs > startMs) }
}

data class RecitationChapter(
    val surah: Int,
    val verseCount: Int,
    val full: AudioFile? = null,
    val verses: Map<Int, AudioFile> = emptyMap(),
    val rights: RecordingPermission,
    val timings: List<AyahTiming> = emptyList(),
) {
    init {
        require(surah in 1..114 && verseCount > 0)
        require(full != null || verses.isNotEmpty())
        require(verses.keys.all { it in 1..verseCount })
        if (timings.isNotEmpty()) {
            require(full != null && timings.size == verseCount)
            require(timings.zipWithNext().all { (first, second) -> first.endMs <= second.startMs })
        }
    }
}

data class ReciterRecording(
    val id: String,
    val name: String,
    val tradition: String,
    val style: String,
    val chapters: Map<Int, RecitationChapter>,
) {
    init {
        require(id.matches(Regex("[a-z0-9-]+")))
        require(chapters.isNotEmpty() && chapters.all { (key, chapter) -> key == chapter.surah })
    }

    fun plan(surah: Surah, ref: AyahRef, mode: ListeningMode): ListeningPlan? {
        if (ref.surah != surah.id || ref.verse !in 1..surah.verseCount) return null
        val chapter = chapters[surah.id]?.takeIf { it.verseCount == surah.verseCount } ?: return null
        val verses = when (mode) {
            ListeningMode.AYAH -> ref.verse..ref.verse
            ListeningMode.FROM_AYAH -> ref.verse..surah.verseCount
            ListeningMode.SURAH -> 1..surah.verseCount
        }
        val full = chapter.full
        val tracks = when {
            full != null && chapter.timings.isNotEmpty() -> verses.map { verse ->
                val timing = chapter.timings[verse - 1]
                val start = if (mode == ListeningMode.SURAH && verse == 1) 0 else timing.startMs
                val end = if (mode == ListeningMode.AYAH) timing.endMs else chapter.timings.getOrNull(verse)?.startMs
                ListeningTrack(AyahRef(surah.id, verse), full, start, end)
            }
            mode == ListeningMode.SURAH && full != null -> listOf(ListeningTrack(null, full))
            else -> verses.map { number ->
                ListeningTrack(AyahRef(surah.id, number), chapter.verses[number] ?: return null)
            }
        }
        return ListeningPlan(this, surah, ref, mode, tracks)
    }
}

data class ListeningTrack(
    val reference: AyahRef?,
    val audio: AudioFile,
    val startMs: Int = 0,
    val endMs: Int? = null,
)

data class ListeningPlan(
    val recording: ReciterRecording,
    val surah: Surah,
    val origin: AyahRef,
    val mode: ListeningMode,
    val tracks: List<ListeningTrack>,
)
