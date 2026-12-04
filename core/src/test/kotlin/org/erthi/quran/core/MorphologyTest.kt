package org.erthi.quran.core

import java.io.File
import java.util.zip.GZIPInputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MorphologyTest {
    @Test fun originalCorpusMatchesVerseReferencesAndPreservesTheSourceAnalysis() {
        val asset = File(System.getProperty("erthi.studyAssets"), "qac-morphology-0.4.txt.gz")
        val source = GZIPInputStream(asset.inputStream()).use { it.readBytes() }
        assertEquals("a1d12923815341face765083805d2148ed2d9f5cc3f7d6665219d887675d8c46", VerifiedCorpus.sha256(source))
        val morphology = source.toString(Charsets.UTF_8).lineSequence().let(Morphology::read)
        val verses = File(System.getProperty("erthi.sourceAssets"), "verses.txt").useLines { lines ->
            lines.filter { it.firstOrNull()?.isDigit() == true }.map {
                val fields = it.split('|', limit = 3)
                AyahRef(fields[0].toInt(), fields[1].toInt())
            }.toList()
        }
        assertEquals(verses, morphology.words.map { it.ref }.distinct())
        assertEquals(77_429, morphology.words.size)
        assertEquals(27_462, morphology.words.count { it.roots.isEmpty() })
        assertEquals(morphology.word("نَعْبُدُ"), morphology.word("نعبد"))
        assertTrue(morphology.word("نعبد").any { it.ref == AyahRef(1, 5) && it.position == 2 && "عبد" in it.roots })
        assertTrue(morphology.word("أهلك").flatMap { it.roots }.containsAll(listOf("اهل", "هلك")))
        assertTrue(morphology.word("إياك").any { it.ref == AyahRef(1, 5) && it.roots.isEmpty() })
        val merciful = morphology.root("رَحِم").filter { it.ref == AyahRef(1, 1) || it.ref == AyahRef(1, 3) }
        assertEquals(4, merciful.size)
        assertEquals(2, merciful.map { it.ref }.distinct().size)
        assertTrue(morphology.root("ظظظظ").isEmpty())
    }
}
