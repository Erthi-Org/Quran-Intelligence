package org.erthi.quran.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import org.erthi.quran.core.ArabicText
import org.erthi.quran.core.AyahRef
import org.erthi.quran.core.CorpusSource
import org.erthi.quran.core.Counts
import org.erthi.quran.core.Distribution
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.erthi.quran.core.QuranIndex
import org.erthi.quran.core.SearchMode
import org.erthi.quran.core.Surah

private const val WordMethod = "الكلمات: مقاطع تفصلها المسافات وتحتوي حرفًا أو رقمًا."
private const val LetterMethod = "الحروف: المحارف المصنّفة حروفًا وفق يونيكود بعد استثناء التطويل وعلامات التلاوة من U+06D6 إلى U+06ED."
private const val NormalizeMethod = "التطبيع: حذف علامات التشكيل والتطويل وعلامات U+06D6 إلى U+06ED، وتحويل أ، إ، آ، ٱ إلى ا، وى إلى ي، ودمج تتابع المسافات."
private fun sourceSummary(source: CorpusSource) = "${source.provider} · ${source.edition} · ${source.numbering}"
private fun modeName(mode: SearchMode) = if (mode == SearchMode.EXACT) "مطابق" else "مطبّع"
private fun Counts.summary() = "${arNumber(verses)} آية · ${arNumber(words)} كلمة · ${arNumber(letters)} حرف"

@Composable
internal fun StatisticsScreen(
    index: QuranIndex,
    mode: SearchMode,
    onRead: (AyahRef) -> Unit,
    onSource: () -> Unit,
) {
    var frequency by rememberSaveable { mutableStateOf(false) }
    var word by rememberSaveable { mutableStateOf("") }
    var submitted by rememberSaveable { mutableStateOf("") }
    var frequencyMode by rememberSaveable(mode) { mutableStateOf(mode) }
    val valid = isSingleWord(submitted)
    val distribution = wordDistribution(index, submitted, frequencyMode, valid && frequency)
    ReadingWidth {
        LazyColumn(contentPadding = ScreenPadding, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(sourceSummary(index.corpus.source), style = MaterialTheme.typography.bodyMedium)
                    Text(WordMethod, style = MaterialTheme.typography.bodySmall)
                    Text(LetterMethod, style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = onSource) { Text("المصدر وطريقة الحساب") }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(!frequency, { frequency = false }, { Text("السور") })
                        FilterChip(frequency, { frequency = true }, { Text("تكرار كلمة") })
                    }
                }
            }
            if (frequency) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(word, { word = it }, Modifier.fillMaxWidth(),
                            label = { Text("الكلمة المراد عدّها") }, singleLine = true)
                        SearchModes(frequencyMode) { frequencyMode = it }
                        OutlinedButton(onClick = { submitted = word.trim() }, enabled = word.isNotBlank()) { Text("احسب التكرار") }
                        if (submitted.isNotEmpty()) {
                            Text(when {
                                !valid -> "أدخل كلمة واحدة"
                                distribution == null -> "جارٍ حساب التكرار"
                                else -> "«$submitted» · ${arNumber(distribution.sumOf { it.occurrences })} موضعًا · ${modeName(frequencyMode)}"
                            })
                        }
                    }
                }
                items(distribution.orEmpty(), key = { it.surah.id }) {
                    ListItem(headlineContent = { Text(it.surah.name) }, trailingContent = { Text(arNumber(it.occurrences)) })
                }
            } else {
                item {
                    Card {
                        Column(Modifier.fillMaxWidth().padding(16.dp)) {
                            Text("${arNumber(index.counts.surahs)} سورة", style = MaterialTheme.typography.headlineSmall)
                            Text(index.counts.summary())
                        }
                    }
                }
                items(index.corpus.surahs, key = { it.id }) { surah ->
                    Card(onClick = { onRead(AyahRef(surah.id, 1)) }) {
                        ListItem(headlineContent = { Text(surah.name, style = MaterialTheme.typography.titleLarge) },
                            supportingContent = { Text(index.counts(surah.id).summary()) })
                    }
                }
            }
        }
    }
}

@Composable
internal fun ComparisonScreen(index: QuranIndex, searchMode: SearchMode) {
    var first by rememberSaveable { mutableStateOf(1) }
    var second by rememberSaveable { mutableStateOf(2) }
    var byWord by rememberSaveable { mutableStateOf(false) }
    var firstWord by rememberSaveable { mutableStateOf("") }
    var secondWord by rememberSaveable { mutableStateOf("") }
    var frequencyMode by rememberSaveable(searchMode) { mutableStateOf(searchMode) }
    val surahA = index.corpus.surahs[first - 1]
    val surahB = index.corpus.surahs[second - 1]
    val countsA = index.counts(first)
    val countsB = index.counts(second)
    val bothWords = byWord && isSingleWord(firstWord.trim()) && isSingleWord(secondWord.trim())
    val firstResult = wordDistribution(index, firstWord, frequencyMode, bothWords)
    val secondResult = wordDistribution(index, secondWord, frequencyMode, bothWords)
    val wordsReady = bothWords && firstResult != null && secondResult != null
    val firstDistribution = remember(firstResult) { firstResult.orEmpty().associate { it.surah.id to it.occurrences } }
    val secondDistribution = remember(secondResult) { secondResult.orEmpty().associate { it.surah.id to it.occurrences } }
    val differences = index.corpus.surahs.filter { it.id in firstDistribution || it.id in secondDistribution }
    val method = "$WordMethod\n$LetterMethod\n$NormalizeMethod\n${index.corpus.source.basmala}"
    val report = if (!byWord || wordsReady) buildString {
        appendLine("إرثي — المقارنات القرآنية")
        appendLine(sourceSummary(index.corpus.source))
        appendLine(index.corpus.source.license)
        appendLine(index.corpus.source.sourceUrl)
        appendLine("SHA-256  ${index.corpus.source.sha256}")
        appendLine(method)
        if (byWord) {
            appendLine("تكرار «${firstWord.trim()}» و«${secondWord.trim()}» · ${modeName(frequencyMode)}")
            appendLine("المجموع · ${firstDistribution.values.sum()} / ${secondDistribution.values.sum()}")
            differences.forEach { appendLine("${it.name}\t${firstDistribution[it.id] ?: 0}\t${secondDistribution[it.id] ?: 0}") }
        } else {
            appendLine("${surahA.name} · ${countsA.summary()}")
            appendLine("${surahB.name} · ${countsB.summary()}")
            appendLine("الأولى ناقص الثانية · " + countDifference(countsA, countsB))
        }
    } else ""
    ReadingWidth {
        LazyColumn(contentPadding = ScreenPadding, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(sourceSummary(index.corpus.source))
                    Text(WordMethod, style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(!byWord, { byWord = false }, { Text("السور") })
                        FilterChip(byWord, { byWord = true }, { Text("الكلمات") })
                    }
                    if (byWord) {
                        OutlinedTextField(firstWord, { firstWord = it }, Modifier.fillMaxWidth(),
                            label = { Text("الكلمة الأولى") }, singleLine = true)
                        OutlinedTextField(secondWord, { secondWord = it }, Modifier.fillMaxWidth(),
                            label = { Text("الكلمة الثانية") }, singleLine = true)
                        SearchModes(frequencyMode) { frequencyMode = it }
                        if (bothWords && !wordsReady) Text("جارٍ حساب التكرار")
                        if (wordsReady) Text("المجموع · ${arNumber(firstDistribution.values.sum())} / ${arNumber(secondDistribution.values.sum())}")
                    } else {
                        SurahPicker("السورة الأولى", surahA, index.corpus.surahs) { first = it }
                        Text(countsA.summary())
                        SurahPicker("السورة الثانية", surahB, index.corpus.surahs) { second = it }
                        Text(countsB.summary())
                        Text("الأولى ناقص الثانية · " + countDifference(countsA, countsB))
                    }
                    if (report.isNotBlank()) SaveTextButton("تصدير التقرير", "مقارنات-إرثي.txt", report)
                }
            }
            if (byWord && wordsReady) items(differences, key = { it.id }) {
                ListItem(headlineContent = { Text(it.name) }, trailingContent = {
                    Text("${arNumber(firstDistribution[it.id] ?: 0)} / ${arNumber(secondDistribution[it.id] ?: 0)}")
                })
            }
        }
    }
}

@Composable
private fun wordDistribution(index: QuranIndex, word: String, mode: SearchMode, enabled: Boolean): List<Distribution>? {
    var result by remember(index, word, mode, enabled) { mutableStateOf<List<Distribution>?>(null) }
    LaunchedEffect(index, word, mode, enabled) {
        if (enabled) result = withContext(Dispatchers.Default) { index.frequency(word, mode) }
    }
    return result
}

private fun countDifference(a: Counts, b: Counts) =
    "${arNumber(a.verses - b.verses)} آية · ${arNumber(a.words - b.words)} كلمة · ${arNumber(a.letters - b.letters)} حرف"

private fun isSingleWord(word: String) = ArabicText.tokens(word).singleOrNull()?.text == word

@Composable
private fun SurahPicker(label: String, selected: Surah, surahs: List<Surah>, onSelect: (Int) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { expanded = true }) { Text("$label · ${selected.name}") }
        DropdownMenu(expanded, { expanded = false }, modifier = Modifier.heightIn(max = 340.dp)) {
            surahs.forEach { surah ->
                DropdownMenuItem(
                    text = { Text("${arNumber(surah.id)} · ${surah.name}") },
                    onClick = { onSelect(surah.id); expanded = false },
                )
            }
        }
    }
}

@Composable
internal fun SourceScreen(source: CorpusSource) {
    val uri = LocalUriHandler.current
    ReadingWidth {
        LazyColumn(contentPadding = ScreenPadding, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Text(sourceSummary(source), style = MaterialTheme.typography.headlineSmall)
                Text("الرواية · ${source.riwayah}")
                Text(source.basmala, Modifier.padding(top = 8.dp))
            }
            item { Text(WordMethod) }
            item { Text(LetterMethod) }
            item { Text(NormalizeMethod) }
            item {
                Text("البحث المطابق يقارن المحارف حرفيًا بعد قصّ المسافات الخارجية للاستعلام. البحثان يعملان داخل حدود الآية. عدد النتائج في البحث هو عدد الآيات المطابقة، وتكرار الكلمة في الإحصاءات هو عدد مواضعها.")
            }
            item {
                Text("${source.license}\n${source.datasetVersion}\nتاريخ الاستيراد: ${source.importedOn}\nSHA-256  ${source.sha256}")
                TextButton(onClick = { uri.openUri(source.sourceUrl) }) { Text("موقع مصدر النص") }
                TextButton(onClick = { uri.openUri(source.licenseUrl) }) { Text("شروط استخدام النص") }
            }
        }
    }
}
