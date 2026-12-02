package org.erthi.quran.core

enum class SearchMode { EXACT, NORMALIZED }
data class TextSpan(val start: Int, val endExclusive: Int)
data class SearchHit(val ayah: Ayah, val spans: List<TextSpan>, val mode: SearchMode)

const val SEARCH_QUERY_LIMIT = 512
data class Token(val position: Int, val text: String, val normalized: String)
data class Counts(val surahs: Int, val verses: Int, val words: Int, val letters: Int)
data class Distribution(val surah: Surah, val occurrences: Int)

object ArabicText {
    const val TOKEN_RULE = "whitespace-letters-v1"
    const val NORMALIZATION_RULE = "arabic-search-v1"
    fun tokens(text: String): List<Token> = buildList {
        var start = 0
        var hasLetterOrDigit = false
        fun appendToken(end: Int) {
            if (hasLetterOrDigit) {
                val word = text.substring(start, end)
                add(Token(size + 1, word, normalize(word)))
            }
        }
        text.forEachIndexed { index, char ->
            if (char in '\t'..'\r' || Character.isSpaceChar(char)) {
                appendToken(index)
                start = index + 1
                hasLetterOrDigit = false
            } else if (!hasLetterOrDigit && char.isLetterOrDigit()) {
                hasLetterOrDigit = true
            }
        }
        appendToken(text.length)
    }

    fun normalize(text: String): String = buildString(text.length) {
        text.forEach { char ->
            when {
                char.isIgnoredInSearch() -> Unit
                char.isWhitespace() -> if (lastOrNull() != ' ') append(' ') else Unit
                else -> append(char.foldSearchLetter())
            }
        }
    }

    internal data class Mapped(val text: String, val starts: IntArray, val ends: IntArray)

    internal fun mapped(original: String): Mapped {
        val normalized = StringBuilder()
        val starts = mutableListOf<Int>()
        val ends = mutableListOf<Int>()
        original.forEachIndexed { index, char ->
            when {
                char.isIgnoredInSearch() -> {
                    if (ends.isNotEmpty()) ends[ends.lastIndex] = index + 1
                }
                char.isWhitespace() -> {
                    if (normalized.lastOrNull() == ' ') ends[ends.lastIndex] = index + 1
                    else {
                        normalized.append(' ')
                        starts.add(index)
                        ends.add(index + 1)
                    }
                }
                else -> {
                    normalized.append(char.foldSearchLetter())
                    starts.add(index)
                    ends.add(index + 1)
                }
            }
        }
        return Mapped(normalized.toString(), starts.toIntArray(), ends.toIntArray())
    }

    internal fun isWordCharacter(char: Char?) =
        char != null && (char.isLetterOrDigit() || char.category in combiningMarks)

    private fun Char.isIgnoredInSearch() =
        this == '\u0640' || this in '\u06D6'..'\u06ED' || category in combiningMarks

    private fun Char.foldSearchLetter() = when (this) {
        'أ', 'إ', 'آ', 'ٱ' -> 'ا'
        'ى' -> 'ي'
        else -> this
    }

    private val combiningMarks = setOf(
        CharCategory.NON_SPACING_MARK,
        CharCategory.COMBINING_SPACING_MARK,
        CharCategory.ENCLOSING_MARK,
    )
}

class QuranIndex(val corpus: VerifiedCorpus) {
    private val ayahsBySurah = corpus.ayahs.groupBy { it.ref.surah }
    private val normalized = corpus.ayahs.associate { it.ref to ArabicText.mapped(it.text) }
    private val tokensByAyah = corpus.ayahs.associate { it.ref to ArabicText.tokens(it.text) }
    private val surahCounts = corpus.surahs.associate { surah ->
        surah.id to count(ayahsBySurah.getValue(surah.id), 1)
    }

    fun ayahs(surah: Int): List<Ayah> = ayahsBySurah[surah].orEmpty()
    fun ayah(ref: AyahRef): Ayah? = ayahs(ref.surah).getOrNull(ref.verse - 1)
    fun indexedText(ref: AyahRef): String = normalized.getValue(ref).text
    fun tokens(ref: AyahRef): List<Token> = tokensByAyah.getValue(ref)
    fun counts(surah: Int): Counts = surahCounts.getValue(surah)
    val counts = Counts(corpus.surahs.size, corpus.ayahs.size,
        surahCounts.values.sumOf { it.words }, surahCounts.values.sumOf { it.letters })

    fun search(query: String, mode: SearchMode): List<SearchHit> {
        if (query.length > SEARCH_QUERY_LIMIT) return emptyList()
        val needle = (if (mode == SearchMode.NORMALIZED) ArabicText.normalize(query) else query).trim()
        if (needle.isEmpty()) return emptyList()
        return corpus.ayahs.mapNotNull { ayah ->
            val mapped = if (mode == SearchMode.NORMALIZED) normalized.getValue(ayah.ref) else null
            val spans = findSpans(mapped?.text ?: ayah.text, needle).map { span ->
                if (mapped == null) span else TextSpan(
                    mapped.starts[span.start], mapped.ends[span.endExclusive - 1]
                )
            }
            spans.takeIf { it.isNotEmpty() }?.let { SearchHit(ayah, it, mode) }
        }
    }

    fun frequency(word: String, mode: SearchMode): List<Distribution> {
        val needle = word.trim()
        if (ArabicText.tokens(needle).singleOrNull()?.text != needle) return emptyList()
        val match = if (mode == SearchMode.NORMALIZED) ArabicText.normalize(needle) else needle
        return corpus.surahs.mapNotNull { surah ->
            val count = ayahs(surah.id).sumOf { ayah ->
                tokens(ayah.ref).count { token ->
                    (if (mode == SearchMode.NORMALIZED) token.normalized else token.text) == match
                }
            }
            if (count > 0) Distribution(surah, count) else null
        }
    }

    private fun count(ayahs: List<Ayah>, surahCount: Int) = Counts(
        surahCount,
        ayahs.size,
        ayahs.sumOf { tokens(it.ref).size },
        ayahs.sumOf { ayah -> ayah.text.count { it.isLetter() && it != '\u0640' && it !in '\u06D6'..'\u06ED' } },
    )

    private fun findSpans(text: String, needle: String): List<TextSpan> = buildList {
        var start = text.indexOf(needle)
        while (start >= 0) {
            val end = start + needle.length
            val wholeStart = !ArabicText.isWordCharacter(needle.first()) ||
                !ArabicText.isWordCharacter(text.getOrNull(start - 1))
            val wholeEnd = !ArabicText.isWordCharacter(needle.last()) ||
                !ArabicText.isWordCharacter(text.getOrNull(end))
            if (wholeStart && wholeEnd) add(TextSpan(start, end))
            start = text.indexOf(needle, start + 1)
        }
    }
}
