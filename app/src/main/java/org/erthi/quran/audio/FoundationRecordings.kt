package org.erthi.quran.audio

import java.io.IOException
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import org.erthi.quran.core.AudioFile
import org.erthi.quran.core.AyahTiming
import org.erthi.quran.core.RecitationChapter
import org.erthi.quran.core.ReciterRecording
import org.erthi.quran.core.RecordingPermission
import org.erthi.quran.core.Surah
import org.json.JSONObject

private const val ChapterHost = "https://download.quranicaudio.com"
private const val TablawiPath = "/everyayah/Mohammad_al_Tablaway_128kbps/"
private const val FoundationTerms = "https://api-docs.quran.com/legal/developer-terms/"

private data class ChapterRecording(
    val id: String, val reader: String, val tradition: String, val style: String,
    val source: Int, val directory: String, val padded: Boolean,
)

private val chapterRecordings = listOf(
    ChapterRecording("fares", "فارس عباد", "", "تلاوة كاملة", 14, "/quran/fares/", true),
    ChapterRecording("maher", "ماهر المعيقلي", "", "تسجيل ١٤٤٠ هـ", 159, "/quran/maher_almu3aiqly/year1440/", true),
    ChapterRecording("husary", "محمود خليل الحصري", "حفص عن عاصم", "مرتل", 6, "/qdc/khalil_al_husary/murattal/", false),
    ChapterRecording("minshawi", "محمد صديق المنشاوي", "حفص عن عاصم", "مرتل", 9, "/qdc/siddiq_minshawi/murattal/", false),
)

internal fun foundationRecordings(surahs: List<Surah>): List<ReciterRecording> {
    if (surahs.isEmpty()) return emptyList()
    return chapterRecordings.map { recording ->
        val permission = permission("https://quranicaudio.com/quran/${recording.source}")
        ReciterRecording(
            id = "qf-${recording.id}", name = recording.reader, tradition = recording.tradition,
            style = recording.style,
            chapters = surahs.associate { surah ->
                val number = if (recording.padded) threeDigits(surah.id) else surah.id.toString()
                surah.id to RecitationChapter(surah.id, surah.verseCount,
                    full = AudioFile("$ChapterHost${recording.directory}$number.mp3"), rights = permission)
            },
        )
    } + ReciterRecording(
        id = "qf-tablawi", name = "محمد محمود الطبلاوي", tradition = "", style = "تسجيل الآيات",
        chapters = surahs.associate { surah ->
            val permission = permission("https://api-docs.quran.com/docs/sdk/javascript/audio/")
            surah.id to RecitationChapter(surah.id, surah.verseCount, rights = permission,
                verses = (1..surah.verseCount).associateWith { verse ->
                    AudioFile("https://mirrors.quranicaudio.com$TablawiPath${threeDigits(surah.id)}${threeDigits(verse)}.mp3")
                },
            )
        },
    )
}

internal fun fetchFoundationTimings(recording: ReciterRecording, surah: Surah): ReciterRecording {
    val source = chapterRecordings.first { recording.id == "qf-${it.id}" }
    @Suppress("DEPRECATION")
    val url = URL("https://api.quran.com/api/v4/chapter_recitations/${source.source}/${surah.id}?segments=true")
    val request = url.openConnection() as HttpsURLConnection
    try {
        request.instanceFollowRedirects = false
        request.connectTimeout = 10_000
        request.readTimeout = 10_000
        request.setRequestProperty("Accept", "application/json")
        request.setRequestProperty("User-Agent", "ErthiAyat/0.1 (https://github.com/Erthi-Org/Quran-Intelligence)")
        if (request.responseCode != 200) throw IOException("Recitation timing is unavailable")
        val json = request.inputStream.bufferedReader().use { input ->
            val buffer = CharArray(8_192)
            buildString {
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    require(length + count <= 2_000_000) { "Recitation timing response is too large" }
                    append(buffer, 0, count)
                }
            }
        }
        return applyFoundationTimings(recording, surah, json)
    } finally {
        request.disconnect()
    }
}

internal fun applyFoundationTimings(recording: ReciterRecording, surah: Surah, json: String): ReciterRecording {
    val chapter = recording.chapters.getValue(surah.id)
    val audio = requireNotNull(chapter.full)
    val metadata = JSONObject(json).getJSONObject("audio_file")
    require(metadata.getInt("chapter_id") == surah.id)
    val sourceAudio = metadata.getString("audio_url").replace("/year1440//", "/year1440/")
    require(approvedAudioUrl(sourceAudio) == approvedAudioUrl(audio.url))
    val matches = metadata.getJSONArray("timestamps")
    require(matches.length() == surah.verseCount && chapter.verseCount == surah.verseCount)
    val cues = List(matches.length()) { index ->
        val item = matches.getJSONObject(index)
        require(item.getString("verse_key") == "${surah.id}:${index + 1}")
        AyahTiming(item.getInt("timestamp_from"), item.getInt("timestamp_to"))
    }
    return recording.copy(chapters = recording.chapters + (surah.id to chapter.copy(timings = cues)))
}

internal val ReciterRecording.requiresFoundationConsent: Boolean get() = id.startsWith("qf-")

internal fun isFoundationAudioHost(host: String?, path: String): Boolean = when (host) {
    "download.quranicaudio.com" -> chapterRecordings.any { recording ->
        if (!path.startsWith(recording.directory)) false
        else path.removePrefix(recording.directory).matches(if (recording.padded) paddedChapter else chapter)
    }
    "mirrors.quranicaudio.com" -> path.startsWith(TablawiPath) &&
        path.removePrefix(TablawiPath).matches(verseFile)
    else -> false
}

private val paddedChapter = Regex("[0-9]{3}\\.mp3")
private val chapter = Regex("[0-9]{1,3}\\.mp3")
private val verseFile = Regex("[0-9]{6}\\.mp3")

private fun threeDigits(value: Int) = value.toString().padStart(3, '0')

private fun permission(source: String) = RecordingPermission(
    publisher = "Quran Foundation · QuranicAudio",
    evidence = source,
    licence = "شروط Quran Foundation",
    licenceUrl = FoundationTerms,
    allowsDownload = false,
)
