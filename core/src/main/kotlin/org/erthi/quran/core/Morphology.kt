package org.erthi.quran.core

data class WordAnalysis(val ref: AyahRef, val position: Int, val form: String, val roots: Set<String>)

class Morphology private constructor(val words: List<WordAnalysis>) {
    private val wordsByForm = words.groupBy { ArabicText.normalize(it.form).trim() }
    private val wordsByRoot = buildMap<String, MutableList<WordAnalysis>> {
        words.forEach { word ->
            word.roots.map(ArabicText::normalize).distinct().forEach { root ->
                getOrPut(root) { mutableListOf() }.add(word)
            }
        }
    }

    fun word(query: String): List<WordAnalysis> = wordsByForm[ArabicText.normalize(query).trim()].orEmpty()
    fun root(query: String): List<WordAnalysis> = wordsByRoot[ArabicText.normalize(query).trim()].orEmpty()

    companion object {
        fun read(source: Sequence<String>): Morphology {
            val words = mutableListOf<WordAnalysis>()
            val form = StringBuilder()
            val roots = linkedSetOf<String>()
            var currentRef = AyahRef(0, 0)
            var currentPosition = 0
            var segment = 0
            fun finishWord() {
                if (currentPosition > 0) {
                    words.add(WordAnalysis(currentRef, currentPosition, form.toString().trim(), roots.toSet()))
                }
                form.clear()
                roots.clear()
            }

            source.filter { it.startsWith("(") }.forEach { line ->
                val fields = line.split('\t', limit = 4)
                require(fields.size == 4)
                val location = fields.first().removeSurrounding("(", ")").split(':').map(String::toInt)
                require(location.size == 4 && location.all { it > 0 })
                val (surah, verse, position, order) = location
                val reference = AyahRef(surah, verse)
                if (reference != currentRef || position != currentPosition) {
                    finishWord()
                    currentRef = reference
                    currentPosition = position
                    segment = 0
                }
                require(order == ++segment)
                form.append(buckwalter(fields[1]))
                fields[3].split('|').filter { it.startsWith("ROOT:") }.forEach {
                    roots.add(buckwalter(it.removePrefix("ROOT:")))
                }
            }
            finishWord()
            require(words.isNotEmpty())
            return Morphology(words)
        }

        private const val Buckwalter = "'>&<}AbptvjHx d*rzs\$SDTZEg_fqklmnhwYyFNKaui~o^#`{:@\"[;,.!-+%]"
        private const val Arabic = "ءأؤإئابةتثجحخ دذرزسشصضطظعغـفقكلمنهوىيًٌٍَُِّْٰٓٔٱۣۜ۟۠ۢۥۦ۪ۭۨ۫۬"

        private fun buckwalter(value: String) = value.map { char ->
            val index = Buckwalter.indexOf(char)
            require(index >= 0) { "Unknown Quranic Arabic Corpus character: $char" }
            Arabic[index]
        }.joinToString("")
    }
}
