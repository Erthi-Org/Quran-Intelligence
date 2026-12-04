package org.erthi.quran.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.erthi.quran.QuranViewModel
import org.erthi.quran.audio.PlaybackPhase
import org.erthi.quran.core.ArabicText
import org.erthi.quran.core.Ayah
import org.erthi.quran.core.AyahRef
import org.erthi.quran.core.QuranIndex
import org.erthi.quran.core.SearchHit
import org.erthi.quran.core.SearchMode
import org.erthi.quran.core.SEARCH_QUERY_LIMIT
import org.erthi.quran.data.BookmarkRow

internal const val SearchLimitMessage = "الحد الأقصى للاستعلام ٥١٢ وحدة نصية"

@Composable
internal fun ReadingPanes(
    index: QuranIndex,
    settings: org.erthi.quran.data.UserSettings,
    bookmarks: Set<AyahRef>,
    onBookmark: (AyahRef, Boolean) -> Unit,
    onNavigate: (AyahRef) -> Unit,
    hint: String,
    model: QuranViewModel,
    onTafsir: (AyahRef) -> Unit,
    list: @Composable ((AyahRef) -> Unit) -> Unit,
) {
    var surah by rememberSaveable { mutableStateOf(0) }
    var verse by rememberSaveable { mutableStateOf(0) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val minimumWidth = (710 * LocalDensity.current.fontScale.coerceIn(1f, 1.7f)).dp
        if (maxWidth < minimumWidth || maxHeight < 340.dp) {
            list(onNavigate)
        } else {
            Row(Modifier.fillMaxSize()) {
                Box(Modifier.weight(0.43f)) { list { surah = it.surah; verse = it.verse } }
                VerticalDivider()
                Column(Modifier.weight(0.57f).fillMaxSize()) {
                    val selected = index.corpus.surahs.getOrNull(surah - 1)
                    if (selected == null) Text(hint, Modifier.padding(24.dp))
                    else {
                        Text("سورة ${selected.name}", Modifier.padding(16.dp).semantics { heading() },
                            style = MaterialTheme.typography.titleLarge)
                        androidx.compose.runtime.key(surah, verse) {
                            ReaderScreen(index, AyahRef(surah, verse), settings.readerScale, bookmarks, onBookmark, model, settings.preferredRecording, onTafsir)
                        }
                    }
                }
            }
        }
    }
}

internal fun Modifier.moveFocusOnTab(focus: FocusManager, next: FocusRequester? = null) = onPreviewKeyEvent { event ->
    if (event.key != Key.Tab) false
    else {
        if (event.type == KeyEventType.KeyDown) {
            when {
                event.isShiftPressed -> focus.moveFocus(FocusDirection.Previous)
                next != null -> next.requestFocus()
                else -> focus.moveFocus(FocusDirection.Next)
            }
        }
        true
    }
}

internal val ScreenPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)

@Composable
internal fun ReadingWidth(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Box(Modifier.widthIn(max = 820.dp).fillMaxSize()) { content() }
    }
}

@Composable
internal fun SurahIndexScreen(index: QuranIndex, onRead: (AyahRef) -> Unit) {
    var filter by rememberSaveable { mutableStateOf("") }
    val focus = LocalFocusManager.current
    val matches = remember(index, filter) {
        val term = ArabicText.normalize(filter).trim()
        val number = parseNumber(term)
        index.corpus.surahs.filter { it.id == number || ArabicText.normalize(it.name).contains(term) }
    }
    ReadingWidth {
        Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            OutlinedTextField(filter, { filter = it }, modifier = Modifier.fillMaxWidth().moveFocusOnTab(focus),
                label = { Text("اسم السورة أو رقمها") }, singleLine = true,
                leadingIcon = { Icon(Icons.Outlined.Search, null) })
            LazyColumn(contentPadding = PaddingValues(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (matches.isEmpty()) item { Text("لا توجد سور مطابقة") }
                items(matches, key = { it.id }) { surah ->
                    Card(onClick = { onRead(AyahRef(surah.id, 1)) }, colors = sectionCardColors(CardTone.Green)) {
                        ListItem(
                            leadingContent = { Text(arNumber(surah.id), fontWeight = FontWeight.Bold) },
                            headlineContent = { Text(surah.name, style = MaterialTheme.typography.headlineSmall) },
                            trailingContent = { Text("${arNumber(surah.verseCount)} آية") },
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun ReaderScreen(
    index: QuranIndex,
    reference: AyahRef,
    scale: Float,
    bookmarks: Set<AyahRef>,
    onBookmark: (AyahRef, Boolean) -> Unit,
    model: QuranViewModel,
    preferredRecording: String?,
    onTafsir: (AyahRef) -> Unit,
) {
    val surah = index.corpus.surahs.getOrNull(reference.surah - 1)
    val ayahs = index.ayahs(reference.surah)
    if (surah == null || index.ayah(reference) == null) {
        Text("مرجع الآية غير موجود", Modifier.padding(24.dp))
        return
    }
    val list = rememberLazyListState(initialFirstVisibleItemIndex = reference.verse - 1)
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    var jump by rememberSaveable { mutableStateOf("") }
    var jumpError by rememberSaveable { mutableStateOf(false) }
    val jumpFocus = remember { FocusRequester() }
    val playback by model.recitationPlayer.playback.collectAsStateWithLifecycle()
    val playing = playback?.takeIf { it.phase == PlaybackPhase.PLAYING }?.track?.reference
    var listeningVerse by rememberSaveable(reference) { mutableStateOf<Int?>(null) }
    var chapterEntry by rememberSaveable(reference) { mutableStateOf(false) }
    listeningVerse?.let { number ->
        RecitationDialog(model, surah, AyahRef(surah.id, number), preferredRecording, chapterEntry) {
            listeningVerse = null
        }
    }
    fun jumpToVerse() {
        val verse = parseNumber(jump)
        jumpError = verse == null || verse !in 1..surah.verseCount
        if (verse != null && !jumpError) {
            focus.clearFocus()
            scope.launch { list.scrollToItem(verse - 1) }
        }
    }
    ReadingWidth {
        Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    jump, { jump = it; jumpError = false }, Modifier.weight(1f).moveFocusOnTab(focus, jumpFocus),
                    label = { Text("رقم الآية") }, isError = jumpError, singleLine = true,
                    supportingText = if (jumpError) ({ Text("أدخل رقمًا بين ١ و${arNumber(surah.verseCount)}") }) else null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = { jumpToVerse() }),
                )
                Button(onClick = ::jumpToVerse, modifier = Modifier.focusRequester(jumpFocus)) { Text("انتقل") }
            }
            TextButton(onClick = {
                chapterEntry = true
                listeningVerse = 1
            }) { Text("استمع للسورة كاملة") }
            LazyColumn(state = list, contentPadding = PaddingValues(vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(ayahs, key = { it.ref.verse }) { ayah ->
                    ayah.opening?.let {
                        Text(it, Modifier.fillMaxWidth().padding(12.dp), fontFamily = Amiri,
                            fontSize = (23 * scale).sp, textAlign = TextAlign.Center)
                    }
                    val saved = ayah.ref in bookmarks
                    Card(
                        shape = RoundedCornerShape(18.dp), border = BorderStroke(
                            if (ayah.ref == playing) 3.dp else if (ayah.ref == reference) 2.dp else 1.dp,
                            if (ayah.ref == playing) MaterialTheme.colorScheme.primary
                            else if (ayah.ref == reference) Gold else MaterialTheme.colorScheme.outlineVariant,
                        ),
                    ) {
                        Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp)) {
                            val verseLabel = "الآية ${arNumber(ayah.ref.verse)}"
                            Text(
                                verseLabel,
                                Modifier.semantics {
                                    heading()
                                    contentDescription = "سورة ${surah.name}، $verseLabel"
                                },
                                color = MaterialTheme.colorScheme.secondary,
                            )
                            SelectionContainer {
                                Text(ayah.text, Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp),
                                    fontFamily = Amiri, fontSize = (29 * scale).sp, lineHeight = (48 * scale).sp)
                            }
                            if (ayah.ref == playing) Text("تُتلى الآن", style = MaterialTheme.typography.labelMedium)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = {
                                    chapterEntry = false
                                    listeningVerse = ayah.ref.verse
                                }) {
                                    Icon(Icons.Outlined.Headphones, "خيارات تلاوة الآية " + arNumber(ayah.ref.verse))
                                }
                                IconButton(onClick = {
                                    copyText(context, "الآية", "${ayah.text}\n[${surah.name}: ${arNumber(ayah.ref.verse)}]\nTanzil Project · https://tanzil.net/")
                                }) { Icon(Icons.Outlined.ContentCopy, "نسخ الآية ${arNumber(ayah.ref.verse)} مع المرجع") }
                                IconButton(onClick = { onBookmark(ayah.ref, !saved) }) {
                                    Icon(if (saved) Icons.Outlined.Bookmark else Icons.Outlined.BookmarkBorder,
                                        (if (saved) "إزالة حفظ الآية " else "حفظ الآية ") + arNumber(ayah.ref.verse))
                                }
                            }
                            TextButton(onClick = { onTafsir(ayah.ref) }, modifier = Modifier.semantics {
                                contentDescription = "تفسير الآية " + arNumber(ayah.ref.verse)
                            }) { Text("تفسير الآية") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun BookmarksScreen(
    index: QuranIndex,
    bookmarks: List<BookmarkRow>,
    onRead: (AyahRef) -> Unit,
    onRemove: (AyahRef) -> Unit,
) {
    ReadingWidth {
        LazyColumn(contentPadding = ScreenPadding, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (bookmarks.isEmpty()) item { Text("لم تحفظ أي آية بعد. يمكنك الحفظ من المصحف.") }
            items(bookmarks, key = { "${it.surahId}:${it.ayahNumber}" }) { bookmark ->
                val reference = AyahRef(bookmark.surahId, bookmark.ayahNumber)
                val ayah = index.ayah(reference)
                if (ayah == null) {
                    ListItem(headlineContent = { Text("المرجع ${bookmark.surahId}:${bookmark.ayahNumber}") },
                        supportingContent = { Text("المرجع غير متاح في نسخة النص الحالية") },
                        trailingContent = { IconButton(onClick = { onRemove(reference) }) {
                            Icon(Icons.Outlined.Bookmark, "إزالة الحفظ")
                        } })
                } else {
                    AyahResult(index, ayah, onRead, action = {
                        IconButton(onClick = { onRemove(reference) }) {
                            Icon(Icons.Outlined.Bookmark, "إزالة الحفظ")
                        }
                    })
                }
            }
        }
    }
}

@Composable
internal fun SearchScreen(
    index: QuranIndex,
    initialQuery: String,
    mode: SearchMode,
    onMode: (SearchMode) -> Unit,
    onRead: (AyahRef) -> Unit,
) {
    var query by rememberSaveable(initialQuery) { mutableStateOf(initialQuery) }
    var submitted by rememberSaveable(initialQuery) { mutableStateOf(initialQuery) }
    var hits by remember(index, submitted, mode) { mutableStateOf<List<SearchHit>?>(null) }
    val focus = LocalFocusManager.current
    val queryTooLong = query.length > SEARCH_QUERY_LIMIT
    fun submit() {
        if (queryTooLong) return
        submitted = query.trim()
        focus.clearFocus()
    }
    LaunchedEffect(index, submitted, mode) {
        hits = withContext(Dispatchers.Default) { index.search(submitted, mode) }
    }
    ReadingWidth {
        Column(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth().moveFocusOnTab(focus),
                label = { Text("كلمة أو عبارة") }, singleLine = true, isError = queryTooLong,
                supportingText = if (queryTooLong) ({ Text(SearchLimitMessage) }) else null,
                leadingIcon = { IconButton(onClick = ::submit, enabled = !queryTooLong) { Icon(Icons.Outlined.Search, "بحث") } },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { submit() }))
            SearchModes(mode, onMode)
            Text(
                if (mode == SearchMode.EXACT) "تُراعى العلامات والرسم والمسافات كما في النص."
                else "يُتجاهل التشكيل وتُوحّد بعض الحروف في الفهرس.",
                style = MaterialTheme.typography.bodySmall,
            )
            val results = hits
            if (submitted.isNotBlank()) {
                if (results == null) LinearProgressIndicator(Modifier.fillMaxWidth())
                else {
                    Text("${arNumber(results.size)} آية مطابقة", Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                    LazyColumn(contentPadding = PaddingValues(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(results, key = { "${it.ayah.ref.surah}:${it.ayah.ref.verse}" }) {
                            AyahResult(index, it.ayah, onRead, result = it)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun SearchModes(mode: SearchMode, onMode: (SearchMode) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(mode == SearchMode.EXACT, { onMode(SearchMode.EXACT) }, { Text("مطابق") })
        FilterChip(mode == SearchMode.NORMALIZED, { onMode(SearchMode.NORMALIZED) }, { Text("مطبّع") })
    }
}

@Composable
private fun AyahResult(
    index: QuranIndex,
    ayah: Ayah,
    onRead: (AyahRef) -> Unit,
    result: SearchHit? = null,
    action: (@Composable () -> Unit)? = null,
) {
    val surah = index.corpus.surahs[ayah.ref.surah - 1]
    val highlight = MaterialTheme.colorScheme.secondaryContainer
    val onHighlight = MaterialTheme.colorScheme.onSecondaryContainer
    val rendered = buildAnnotatedString {
        append(ayah.text)
        result?.spans?.forEach { addStyle(
            SpanStyle(background = highlight, color = onHighlight, fontWeight = FontWeight.Bold),
            it.start, it.endExclusive,
        ) }
    }
    Card(onClick = { onRead(ayah.ref) }, modifier = Modifier.fillMaxWidth(), colors = sectionCardColors(CardTone.Sand)) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${surah.name} · الآية ${arNumber(ayah.ref.verse)}", Modifier.weight(1f),
                    style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary)
                action?.invoke()
            }
            Text(rendered, fontFamily = Amiri, fontSize = 23.sp, lineHeight = 36.sp)
        }
    }
}

internal fun copyText(context: Context, label: String, text: String) {
    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(label, text))
    if (android.os.Build.VERSION.SDK_INT <= 32) Toast.makeText(context, "تم النسخ", Toast.LENGTH_SHORT).show()
}
