package org.erthi.quran.core

import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.security.MessageDigest
import java.time.LocalDate
import java.util.Properties

data class AyahRef(val surah: Int, val verse: Int)
data class Ayah(val ref: AyahRef, val text: String, val opening: String? = null) {
    val sourceText: String get() = opening?.let { "$it $text" } ?: text
}
data class Surah(val id: Int, val name: String, val verseCount: Int)

data class CorpusSource(
    val provider: String,
    val publisher: String,
    val edition: String,
    val riwayah: String,
    val numbering: String,
    val basmala: String,
    val license: String,
    val licenseUrl: String,
    val sourceUrl: String,
    val sha256: String,
    val surahsSha256: String,
    val importedOn: LocalDate,
    val datasetVersion: String,
    val verseCount: Int,
)

class VerifiedCorpus private constructor(
    val source: CorpusSource,
    val surahs: List<Surah>,
    val ayahs: List<Ayah>,
) {
    companion object {
        fun load(manifest: ByteArray, surahFile: ByteArray, verseFile: ByteArray): VerifiedCorpus {
            val properties = Properties().apply { decode(manifest).reader().use(::load) }
            fun value(key: String) = requireNotNull(properties.getProperty(key)?.trim()?.takeIf(String::isNotEmpty)) {
                "Missing corpus metadata: $key"
            }
            val source = CorpusSource(
                provider = value("provider"),
                publisher = value("publisher"),
                edition = value("edition"),
                riwayah = value("riwayah"),
                numbering = value("numbering"),
                basmala = value("basmala"),
                license = value("license"),
                licenseUrl = value("licenseUrl"),
                sourceUrl = value("sourceUrl"),
                sha256 = value("sha256"),
                surahsSha256 = value("surahsSha256"),
                importedOn = LocalDate.parse(value("importedOn")),
                datasetVersion = value("datasetVersion"),
                verseCount = value("verseCount").toInt(),
            )
            require(sha256(verseFile) == source.sha256) { "Verse SHA-256 mismatch" }
            require(sha256(surahFile) == source.surahsSha256) { "Surah SHA-256 mismatch" }
            val surahs = rows(surahFile).mapIndexed { index, row ->
                val fields = row.split('\t')
                require(fields.size == 3)
                val id = fields[0].toInt()
                val count = fields[2].toInt()
                require(id == index + 1 && fields[1].isNotBlank() && count > 0)
                Surah(id, fields[1], count)
            }
            require(surahs.size == 114) { "Expected 114 ordered surahs" }
            require(surahs.sumOf { it.verseCount.toLong() } == source.verseCount.toLong())
            val rawAyahs = rows(verseFile).map { row ->
                val parts = row.split('|', limit = 3)
                require(parts.size == 3 && parts[2].isNotBlank()) { "Invalid verse record" }
                Ayah(AyahRef(parts[0].toInt(), parts[1].toInt()), parts[2])
            }
            require(rawAyahs.size == source.verseCount) { "Verse total mismatch" }
            var index = 0
            surahs.forEach { surah ->
                for (verse in 1..surah.verseCount) {
                    require(rawAyahs[index++].ref == AyahRef(surah.id, verse)) {
                        "Duplicate, missing, or out-of-order verse at ${surah.id}:$verse"
                    }
                }
            }
            val ayahs = when (value("openingBasmala")) {
                "unprefixed" -> rawAyahs
                "prefixed" -> {
                    val opening = rawAyahs.first().text
                    val headings = listOf(opening, opening.replaceFirst("بِ", "بِّ"))
                    rawAyahs.map { ayah ->
                        if (ayah.ref.verse == 1 && ayah.ref.surah !in setOf(1, 9)) {
                            val heading = headings
                                .firstOrNull { ayah.text.startsWith("$it ") }
                                ?: error("Unrecognized opening basmala at ${ayah.ref.surah}")
                            ayah.copy(text = ayah.text.substring(heading.length + 1), opening = heading)
                                .also { require(it.text.isNotBlank()) }
                        } else ayah
                    }
                }
                else -> error("Unknown opening basmala convention")
            }
            return VerifiedCorpus(source, java.util.Collections.unmodifiableList(surahs), java.util.Collections.unmodifiableList(ayahs))
        }

        fun sha256(bytes: ByteArray): String =
            MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

        private fun decode(bytes: ByteArray) = Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(bytes)).toString()

        private fun rows(bytes: ByteArray) = decode(bytes).lineSequence()
            .filter { it.isNotBlank() && !it.startsWith('#') }.toList()
    }
}
