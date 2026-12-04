package org.erthi.quran.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import java.util.zip.GZIPInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.erthi.quran.core.AyahRef
import org.erthi.quran.core.Morphology
import org.erthi.quran.core.QuranIndex

@Composable
internal fun MorphologyScreen(quran: QuranIndex, onRead: (AyahRef) -> Unit) {
    val context = LocalContext.current
    val uri = LocalUriHandler.current
    val focus = LocalFocusManager.current
    var byRoot by rememberSaveable { mutableStateOf(false) }
    var showForms by rememberSaveable { mutableStateOf(true) }
    var input by rememberSaveable { mutableStateOf("") }
    var query by rememberSaveable { mutableStateOf("") }
    val load by produceState<Result<Morphology>?>(null, context.applicationContext) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                context.assets.open("study/qac-morphology-0.4.txt.gz").use { archive ->
                    GZIPInputStream(archive).bufferedReader().useLines(Morphology::read)
                }
            }
        }
    }
    val index = load?.getOrNull()
    val matches = remember(query, byRoot, index) { if (byRoot) index?.root(query).orEmpty() else index?.word(query).orEmpty() }
    val verses = remember(matches) { matches.groupBy { it.ref } }
    val forms = remember(matches) { matches.groupingBy { it.form }.eachCount().entries.sortedByDescending { it.value } }
    val roots = remember(matches) { matches.flatMap { it.roots }.distinct() }
    fun submit() {
        query = input.trim()
        showForms = true
        focus.clearFocus()
    }
    ReadingWidth {
        LazyColumn(contentPadding = ScreenPadding, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                Column {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(!byRoot, { byRoot = false; query = "" }, { Text("بحث بكلمة") })
                        FilterChip(byRoot, { byRoot = true; query = "" }, { Text("بحث بجذر") })
                    }
                    OutlinedTextField(input, { if (it.length <= 80) input = it }, Modifier.fillMaxWidth(),
                        label = { Text(if (byRoot) "الجذر" else "الكلمة") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { submit() }))
                    OutlinedButton(onClick = ::submit, enabled = index != null && input.isNotBlank()) {
                        Text("اعرض النتائج")
                    }
                    TextButton(onClick = { uri.openUri("https://corpus.quran.com/download/") }) {
                        Text("المصدر · Quranic Arabic Corpus 0.4")
                    }
                    Text("تُعرض تحليلات المصدر بحسب موضع الكلمة، والبحث يقبل الكلمة المشكلة وغير المشكلة. توجد مواضع بلا جذر مُسجّل.")
                }
            }
            when {
                load == null -> item { Text("جارٍ تحميل الفهرس المحلي…") }
                load?.isFailure == true -> item { Text("تعذّر تحميل الفهرس المحلي.") }
                query.isNotEmpty() && matches.isEmpty() -> item { Text("لا توجد مطابقة في الفهرس.") }
                matches.isNotEmpty() -> {
                    item {
                        Text("${arNumber(matches.size)} ورودًا في ${arNumber(verses.size)} آية",
                            Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
                        if (!byRoot) {
                            if (roots.isNotEmpty()) Text("الجذور المسجّلة · ${roots.joinToString("، ")}")
                            if (matches.any { it.roots.isEmpty() }) Text("بعض المواضع دون جذر مسجّل.")
                        } else Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(showForms, { showForms = true }, { Text("الصيغ") })
                            FilterChip(!showForms, { showForms = false }, { Text("الآيات") })
                        }
                    }
                    if (byRoot && showForms) {
                        item { Text("الصيغ وعدد ورودها", Modifier.semantics { heading() }) }
                        items(forms, key = { "form:${it.key}" }) { (form, count) ->
                            Text("$form · ${arNumber(count)}", fontFamily = Amiri)
                        }
                    } else {
                        item { Text("الآيات المطابقة", Modifier.semantics { heading() }) }
                        items(verses.entries.toList(), key = { "verse:${it.key.surah}:${it.key.verse}" }) { (ref, words) ->
                            val ayah = quran.ayah(ref)
                            if (ayah != null) {
                                val surah = quran.corpus.surahs[ref.surah - 1]
                                Card(onClick = { onRead(ref) }) {
                                    ListItem(
                                        headlineContent = { Text("${surah.name} · الآية ${arNumber(ref.verse)}") },
                                        supportingContent = {
                                            Column {
                                                Text(ayah.text, fontFamily = Amiri, style = MaterialTheme.typography.titleLarge)
                                                words.forEach {
                                                    Text("الكلمة ${arNumber(it.position)} · ${it.form} · " +
                                                        it.roots.joinToString("، ").ifEmpty { "دون جذر مسجّل" })
                                                }
                                            }
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
