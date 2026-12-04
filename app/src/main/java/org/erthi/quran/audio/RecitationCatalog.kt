package org.erthi.quran.audio

import android.content.Context
import android.content.res.AssetFileDescriptor
import org.erthi.quran.R
import org.erthi.quran.core.AudioFile
import org.erthi.quran.core.AyahTiming
import org.erthi.quran.core.RecitationChapter
import org.erthi.quran.core.ReciterRecording
import org.erthi.quran.core.RecordingPermission

private fun rights(source: String, shared: Boolean) = RecordingPermission(
    publisher = "عاقب عزيز · Atcovi / Wikimedia Commons",
    evidence = source,
    licence = if (shared) "CC BY-SA 4.0" else "CC0 1.0",
    licenceUrl = if (shared) "https://creativecommons.org/licenses/by-sa/4.0/"
        else "https://creativecommons.org/publicdomain/zero/1.0/",
    allowsDownload = true,
)

private val murattalFatiha = AudioFile(
    url = "https://upload.wikimedia.org/wikipedia/commons/5/5f/Chapter_1%2C_Al-Fatiha_%28Murattal%29_-_Recitation_of_the_Holy_Qur%27an.mp3",
    size = 2351078,
    sha256 = "46fe21a5118957d52ac76f5a6a7fdd7e75d52e4a569619ae3e174a23ce5c82bc",
    entityTag = "f624639812ddfd60574a3fc376ebfaf0",
)
private val mujawwadFatiha = AudioFile(
    url = "https://upload.wikimedia.org/wikipedia/commons/f/f6/Chapter_1%2C_Al-Fatiha_%28Mujawwad%29_-_Recitation_of_the_Holy_Qur%27an.mp3",
    size = 1386546,
    sha256 = "a819a37b86473f01d8f8ed477035bd737bde8530e6efc9486fe9448084bf0bdf",
    entityTag = "be3b4e105e4b558803febc3d0b02624e",
)
private val murattalIkhlas = AudioFile(
    url = "https://upload.wikimedia.org/wikipedia/commons/2/20/Chapter_112%2C_Al-Ikhlas_%28Murattal%29_-_Recitation_of_the_Holy_Qur%27an.mp3",
    size = 1017788,
    sha256 = "9ad15357702fd585cfc9a4cb082c65a7d3930ff34ed1c720f14447a0fc60d361",
    entityTag = "8297e3e976fb03aea964456bf9e5003e",
)
private val verse156 = AudioFile(
    url = "https://upload.wikimedia.org/wikipedia/commons/9/9d/Al-Baqarah_verse_156.mp3",
    size = 656235,
    sha256 = "72d26803da40af47bf6b9d8eed5a90fa044e56167097ddd30ca0796d5622ce9e",
    entityTag = "363eebb225260edd676bd7c99f97de38",
)

// File-level licensing and numbering are reviewed independently of the text corpus.
internal val licensedRecordings = listOf(
    ReciterRecording(
        id = "aaqib-azeez-murattal",
        name = "عاقب عزيز",
        tradition = "حفص عن عاصم",
        style = "مرتل",
        chapters = mapOf(
            1 to RecitationChapter(1, 7, full = murattalFatiha,
                rights = rights("https://commons.wikimedia.org/wiki/File:Chapter_1%2C_Al-Fatiha_%28Murattal%29_-_Recitation_of_the_Holy_Qur%27an.mp3", shared = false)),
            2 to RecitationChapter(2, 286, verses = mapOf(156 to verse156),
                rights = rights("https://commons.wikimedia.org/wiki/File:Al-Baqarah_verse_156.mp3", shared = true)),
            112 to RecitationChapter(112, 4, full = murattalIkhlas,
                rights = rights("https://commons.wikimedia.org/wiki/File:Chapter_112%2C_Al-Ikhlas_%28Murattal%29_-_Recitation_of_the_Holy_Qur%27an.mp3", shared = false)),
        ),
    ),
    ReciterRecording(
        id = "aaqib-azeez-mujawwad",
        name = "عاقب عزيز",
        tradition = "حفص عن عاصم",
        style = "مجود",
        chapters = mapOf(
            1 to RecitationChapter(
                1, 7, full = mujawwadFatiha,
                rights = rights("https://commons.wikimedia.org/wiki/File:Chapter_1%2C_Al-Fatiha_%28Mujawwad%29_-_Recitation_of_the_Holy_Qur%27an.mp3", shared = true),
                // Arabic author captions updated after the 2025-03-27 recording revision.
                timings = listOf(
                    AyahTiming(253, 7968), AyahTiming(7993, 17771),
                    AyahTiming(20142, 25103), AyahTiming(25128, 30036),
                    AyahTiming(30061, 41130), AyahTiming(43248, 50617),
                    AyahTiming(52429, 74039),
                ),
            ),
        ),
    ),
)

internal fun isBundledRecording(audio: AudioFile): Boolean = audio == mujawwadFatiha

internal fun openBundledRecording(context: Context, audio: AudioFile): AssetFileDescriptor? =
    if (isBundledRecording(audio)) context.resources.openRawResourceFd(R.raw.aaqib_fatiha_mujawwad) else null
