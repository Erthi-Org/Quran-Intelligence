package org.erthi.quran.ui

import android.content.res.AssetManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import java.util.zip.GZIPInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.erthi.quran.core.ArabicText
import org.erthi.quran.core.AyahRef
import org.erthi.quran.core.QuranIndex
import org.json.JSONArray
import org.json.JSONObject

private const val TafsirName = "المختصر في تفسير القرآن الكريم"
private const val TafsirAuthor = "إعداد جماعي · مركز تفسير للدراسات القرآنية"
private const val TafsirSource = "https://huggingface.co/datasets/tafsircenter/tafsir-mcp-data"

@Composable
internal fun StudyScreen(onTafsir: () -> Unit, onHadith: () -> Unit, onDhikr: () -> Unit) {
    ReadingWidth {
        LazyColumn(contentPadding = ScreenPadding, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item { Card(onClick = onTafsir) { ListItem(headlineContent = { Text("التفسير") }, supportingContent = { Text(TafsirName) }) } }
            item { Card(onClick = onHadith) { ListItem(headlineContent = { Text("الأحاديث القدسية") }, supportingContent = { Text("مختارات من صحيحي البخاري ومسلم") }) } }
            item { Card(onClick = onDhikr) { ListItem(headlineContent = { Text("الأذكار") }, supportingContent = { Text("الصباح والمساء والنوم وبعد الصلاة") }) } }
        }
    }
}

@Composable
internal fun TafsirSurahs(index: QuranIndex, onSelect: (Int) -> Unit) {
    SurahIndexScreen(index) { onSelect(it.surah) }
}

@Composable
internal fun TafsirVerses(index: QuranIndex, surahId: Int, onTafsir: (AyahRef) -> Unit) {
    val surah = index.corpus.surahs.getOrNull(surahId - 1) ?: return
    var verseFilter by rememberSaveable { mutableStateOf("") }
    val selected = parseNumber(verseFilter)
    val verses = remember(index, surahId, verseFilter) {
        index.ayahs(surahId).filter { verseFilter.isBlank() || it.ref.verse == selected }
    }
    ReadingWidth {
        LazyColumn(contentPadding = ScreenPadding, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                Text("سورة ${surah.name}", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
                OutlinedTextField(verseFilter, { if (it.length <= 4) verseFilter = it }, Modifier.fillMaxWidth(),
                    label = { Text("رقم الآية") }, singleLine = true)
                if (verses.isEmpty()) Text("أدخل رقم آية من ١ إلى ${arNumber(surah.verseCount)}.")
            }
            items(verses, key = { it.ref.verse }) { ayah ->
                Card(onClick = { onTafsir(ayah.ref) }) {
                    ListItem(
                        headlineContent = { Text("الآية ${arNumber(ayah.ref.verse)}") },
                        supportingContent = { Text(ayah.text, fontFamily = Amiri, style = MaterialTheme.typography.titleLarge) },
                    )
                }
            }
        }
    }
}

@Composable
internal fun TafsirDetail(index: QuranIndex, reference: AyahRef) {
    val ayah = index.ayah(reference) ?: return
    val uri = LocalUriHandler.current
    val tafsir = studyAsset(reference) { assets ->
        val json = assets.open("study/mukhtasar-ar.json.gz").use { input ->
            GZIPInputStream(input).bufferedReader().use { JSONArray(it.readText()) }
        }
        val row = (0 until json.length()).asSequence().map(json::getJSONArray)
            .firstOrNull { it.getInt(0) == reference.surah && it.getInt(1) == reference.verse }
        row?.getString(2).orEmpty()
    }
    ReadingWidth {
        LazyColumn(contentPadding = ScreenPadding, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                val surah = index.corpus.surahs[reference.surah - 1]
                Text("${surah.name} · الآية ${arNumber(reference.verse)}",
                    Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
                Text(ayah.text, fontFamily = Amiri, style = MaterialTheme.typography.headlineSmall)
            }
            item {
                Text(TafsirName, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
                Text(TafsirAuthor)
                when {
                    tafsir == null -> Text("جارٍ فتح التفسير المحلي…")
                    tafsir.isFailure -> Text("تعذّر فتح التفسير المحلي.")
                    else -> SelectionContainer {
                        Text(tafsir.getOrThrow().ifEmpty { "لا توجد مادة تفسير لهذا المرجع." },
                            fontFamily = Amiri, style = MaterialTheme.typography.titleLarge)
                    }
                }
                TextButton(onClick = { uri.openUri(TafsirSource) }) { Text("مصدر التفسير · CC BY 4.0") }
            }
        }
    }
}

@Composable
internal fun HadithScreen() {
    var query by rememberSaveable { mutableStateOf("") }
    val records = studyAsset("hadith") { assets -> studyEntries(assets, "hadith") }
    val needle = ArabicText.normalize(query).trim()
    val content = remember(records, needle) { records?.getOrNull()?.filter { it.matches(needle) }.orEmpty() }
    ReadingWidth {
        LazyColumn(contentPadding = ScreenPadding, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                Text("مختارات من صحيحي البخاري ومسلم")
                OutlinedTextField(query, { if (it.length <= 100) query = it }, Modifier.fillMaxWidth(),
                    label = { Text("ابحث في الأحاديث القدسية") }, singleLine = true)
            }
            if (content.isEmpty()) item { StudyLoadMessage(records, "لا توجد مطابقة في المختارات.") }
            items(content, key = { it.reference }) { StudyEntryCard(it) }
        }
    }
}

@Composable
internal fun DhikrScreen() {
    val sections = listOf("الصباح", "المساء", "النوم", "بعد الصلاة")
    var section by rememberSaveable { mutableStateOf(sections.first()) }
    val records = studyAsset("dhikr") { assets -> studyEntries(assets, "dhikr") }
    val content = remember(records, section) { records?.getOrNull()?.filter { it.section == section }.orEmpty() }
    ReadingWidth {
        LazyColumn(contentPadding = ScreenPadding, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                sections.chunked(2).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { label -> FilterChip(section == label, { section = label }, { Text(label) }) }
                    }
                }
            }
            if (content.isEmpty()) item { StudyLoadMessage(records, "لا توجد مادة في هذا القسم.") }
            items(content, key = { it.reference }) { entry ->
                StudyEntryCard(entry) {
                    var showCounter by rememberSaveable { mutableStateOf(false) }
                    var count by rememberSaveable { mutableIntStateOf(0) }
                    FilterChip(showCounter, { showCounter = !showCounter }, { Text("العدّاد") })
                    if (showCounter) {
                        Text("العدد · ${arNumber(count)}" + (entry.repeat?.let { " من ${arNumber(it)}" } ?: ""),
                            Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                        OutlinedButton(enabled = count < (entry.repeat ?: 9_999), onClick = { count += 1 }) {
                            Text("سجّل تكرارًا")
                        }
                        TextButton(enabled = count > 0, onClick = { count = 0 }) { Text("إعادة ضبط العدّاد") }
                    }
                }
            }
        }
    }
}

@Composable
private fun StudyLoadMessage(records: Result<List<StudyEntry>>?, empty: String) {
    Text(when {
        records == null -> "جارٍ فتح المحتوى المحلي…"
        records.isFailure -> "تعذّر فتح المحتوى المحلي."
        else -> empty
    })
}

@Composable
private fun StudyEntryCard(entry: StudyEntry, controls: (@Composable () -> Unit)? = null) {
    val uri = LocalUriHandler.current
    Card {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(entry.title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
            SelectionContainer { Text(entry.text, fontFamily = Amiri, style = MaterialTheme.typography.titleLarge) }
            Text(listOfNotNull(entry.reference, entry.grade).joinToString(" · "))
            TextButton(onClick = { uri.openUri(entry.url) }) { Text("عرض المرجع") }
            controls?.invoke()
        }
    }
}

private data class StudyEntry(
    val reference: String, val title: String, val text: String, val url: String,
    val grade: String?, val section: String?, val repeat: Int?,
) {
    fun matches(needle: String) = listOf(title, text, reference).any { ArabicText.normalize(it).contains(needle) }
}

private fun studyEntries(assets: AssetManager, kind: String): List<StudyEntry> {
    val raw = assets.open("study/hadith-dhikr-ar.json").bufferedReader().use { JSONObject(it.readText()).getJSONArray(kind) }
    return List(raw.length()) { number ->
        val entry = raw.getJSONObject(number)
        StudyEntry(entry.getString("ref"), entry.getString("title"), entry.getString("text"),
            entry.getString("url"), entry.optString("grade").takeIf(String::isNotEmpty),
            entry.optString("section").takeIf(String::isNotEmpty), entry.optInt("repeat").takeIf { it > 0 })
    }
}

@Composable
private fun <T> studyAsset(key: Any, read: (AssetManager) -> T): Result<T>? {
    val assets = LocalContext.current.applicationContext.assets
    val result by produceState<Result<T>?>(null, assets, key) {
        value = null
        value = withContext(Dispatchers.IO) { runCatching { read(assets) } }
    }
    return result
}
