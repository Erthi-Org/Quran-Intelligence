package org.erthi.quran.core

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class CorpusTest {
    private fun asset(file: String) = File(System.getProperty("erthi.sourceAssets"), file).readBytes()

    @Test fun publisherBytesAndEveryDisplaySegmentArePreserved() {
        val verses = asset("verses.txt")
        assertEquals("bf4f57b968d03f4131c070b1e285da9be0e0a108a21c910e872801ca273312c8",
            VerifiedCorpus.sha256(verses))
        assertEquals("28af40807cdf098f2571124665b56679e7eefea778ae7d6597bcce0525088d91",
            VerifiedCorpus.sha256(asset("surahs.tsv")))
        val verified = load(verses)
        val original = verses.toString(Charsets.UTF_8).lineSequence()
            .filter { it.firstOrNull()?.isDigit() == true }.toList()
        val reassembled = verified.ayahs.map { "${it.ref.surah}|${it.ref.verse}|${it.sourceText}" }
        assertEquals(original, reassembled)
        assertEquals(114, verified.surahs.size)
        assertEquals(6_236, verified.ayahs.size)
        assertEquals(6_236, verified.ayahs.map { it.ref }.distinct().size)
        assertEquals(AyahRef(114, 6), verified.ayahs.last().ref)
    }

    @Test fun openingBasmalaIsSeparateOnlyWhereUnnumbered() {
        val index = QuranIndex(load())
        val numbered = index.ayah(AyahRef(1, 1))!!
        assertNull(numbered.opening)
        assertEquals(numbered.text, index.ayah(AyahRef(2, 1))!!.opening)
        assertNull(index.ayah(AyahRef(9, 1))!!.opening)
        assertNull(index.ayah(AyahRef(27, 30))!!.opening)
        assertNotEquals(numbered.text, index.ayah(AyahRef(95, 1))!!.opening)
        assertEquals(112, index.corpus.ayahs.count { it.opening != null })
    }

    @Test fun tamperingIsRejectedBeforeTextCanBeUsed() {
        val modified = asset("verses.txt").apply { this[lastIndex] = 0 }
        assertThrows(IllegalArgumentException::class.java) { load(modified) }
        val changedSurahs = asset("surahs.tsv").apply { this[lastIndex] = 0 }
        assertThrows(IllegalArgumentException::class.java) {
            VerifiedCorpus.load(asset("source.properties"), changedSurahs, asset("verses.txt"))
        }
    }

    @Test fun reorderedDuplicateAndMissingVerseFailEvenWithARecomputedManifest() {
        val rows = asset("verses.txt").toString(Charsets.UTF_8).lines()
        val broken = listOf(
            listOf(rows[1], rows[0]) + rows.drop(2),
            listOf(rows[0], rows[0]) + rows.drop(2),
            rows.drop(1),
        )
        broken.forEach { changed ->
            val bytes = changed.joinToString("\n").toByteArray()
            val digest = VerifiedCorpus.sha256(bytes)
            val manifest = asset("source.properties").toString(Charsets.UTF_8)
                .lineSequence().joinToString("\n") { if (it.startsWith("sha256=")) "sha256=$digest" else it }
            assertThrows(IllegalArgumentException::class.java) {
                VerifiedCorpus.load(manifest.toByteArray(), asset("surahs.tsv"), bytes)
            }
        }
    }

    @Test fun countsReproduceAnIndependentReference() {
        val index = QuranIndex(load())
        assertEquals(Counts(114, 6_236, 77_433, 325_386), index.counts)
        assertEquals(Counts(1, 7, 29, 139), index.counts(1))
        assertEquals(index.counts.words, index.corpus.surahs.sumOf { index.counts(it.id).words })
        assertEquals(listOf(1, 11, 27), index.frequency("بسم", SearchMode.NORMALIZED).map { it.surah.id })
        assertEquals(3, index.frequency("بسم", SearchMode.NORMALIZED).sumOf { it.occurrences })
        assertTrue(index.frequency("بسم الله", SearchMode.NORMALIZED).isEmpty())
    }

    @Test fun exactAndNormalizedSearchUseOriginalCompatibleHighlights() {
        val index = QuranIndex(load())
        assertTrue(index.search("بسم", SearchMode.EXACT).isEmpty())
        val prefix = index.search("بسم", SearchMode.NORMALIZED)
        assertEquals(listOf(AyahRef(1, 1), AyahRef(11, 41), AyahRef(27, 30)), prefix.map { it.ayah.ref })
        val first = prefix.first()
        val span = first.spans.single()
        val highlighted = first.ayah.text.substring(span.start, span.endExclusive)
        assertEquals("بسم", ArabicText.normalize(highlighted))
        assertTrue(highlighted.last().category == CharCategory.NON_SPACING_MARK)
        assertTrue(index.search("بسم   الله", SearchMode.NORMALIZED).any { it.ayah.ref == AyahRef(1, 1) })
        assertTrue(index.search("بسم الله", SearchMode.EXACT).isEmpty())
        assertTrue(index.search(index.ayah(AyahRef(1, 1))!!.text, SearchMode.EXACT).any { it.ayah.ref == AyahRef(1, 1) })
        assertTrue(index.search("ــِ", SearchMode.NORMALIZED).isEmpty())
    }

    @Test fun tokenizerPreservesWhitespaceAndNormalizationRules() {
        val sample = "هُدًى\t۞\u00A0ٱلْحَقّ\u2009إِيمَان"
        val tokens = ArabicText.tokens(sample)
        assertEquals(listOf("هُدًى", "ٱلْحَقّ", "إِيمَان"), tokens.map { it.text })
        assertEquals(listOf("هدي", "الحق", "ايمان"), tokens.map { it.normalized })
        assertEquals(listOf(1, 2, 3), tokens.map { it.position })
        assertEquals(ArabicText.mapped(sample).text, ArabicText.normalize(sample))
    }

    @Test fun queryBoundariesAndPublisherBasmalaRemainStable() {
        val index = QuranIndex(load())
        assertTrue(index.search("", SearchMode.NORMALIZED).isEmpty())
        assertTrue(index.search("\u0000\uFFFD", SearchMode.EXACT).isEmpty())
        assertTrue(index.search("ب".repeat(SEARCH_QUERY_LIMIT + 1), SearchMode.NORMALIZED).isEmpty())
        val first = requireNotNull(index.ayah(AyahRef(1, 1)))
        val phrase = index.search(first.text, SearchMode.EXACT)
        assertTrue(phrase.any { it.ayah == first && it.mode == SearchMode.EXACT })
        assertTrue(phrase.none { it.ayah.ref == AyahRef(2, 1) })
        val normalized = index.search("بسم  الله", SearchMode.NORMALIZED)
        assertTrue(normalized.any { it.ayah.ref == AyahRef(1, 1) })
        assertTrue(normalized.any { it.ayah.ref == AyahRef(27, 30) })
        assertTrue(normalized.none { it.ayah.ref == AyahRef(9, 1) })
        assertEquals(286, index.counts(2).verses)
        assertEquals(6117, index.counts(2).words)
        assertEquals(80, index.counts(114).letters)
    }

    private fun load(verses: ByteArray = asset("verses.txt")) =
        VerifiedCorpus.load(asset("source.properties"), asset("surahs.tsv"), verses)
}
