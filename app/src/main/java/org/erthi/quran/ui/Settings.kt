package org.erthi.quran.ui

import android.content.ActivityNotFoundException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import org.erthi.quran.R
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.erthi.quran.QuranViewModel
import org.erthi.quran.data.Appearance
import org.erthi.quran.data.UserSettings

@Composable
internal fun SettingsScreen(settings: UserSettings, model: QuranViewModel, onSource: () -> Unit) {
    var about by rememberSaveable { mutableStateOf(false) }
    var confirm by rememberSaveable { mutableStateOf(false) }
    var scale by rememberSaveable(settings.readerScale) { mutableStateOf(settings.readerScale) }
    val bookmarks by model.bookmarks.collectAsStateWithLifecycle()
    ReadingWidth {
        LazyColumn(contentPadding = ScreenPadding, verticalArrangement = Arrangement.spacedBy(18.dp)) {
            item {
                Text("حجم خط المصحف · ${arNumber((scale * 100).roundToInt())}٪", style = MaterialTheme.typography.titleMedium)
                Slider(
                    value = scale, onValueChange = { scale = it },
                    onValueChangeFinished = { model.changeScale(scale) }, valueRange = 0.85f..1.75f,
                    modifier = Modifier.semantics { contentDescription = "حجم خط المصحف" },
                )
            }
            item {
                Text("المظهر", style = MaterialTheme.typography.titleMedium)
                val options = @Composable {
                    Appearance.entries.forEach { appearance ->
                        FilterChip(settings.appearance == appearance, { model.changeAppearance(appearance) }, {
                            Text(when (appearance) {
                                Appearance.SYSTEM -> "حسب النظام"
                                Appearance.LIGHT -> "فاتح"
                                Appearance.DARK -> "داكن"
                            })
                        })
                    }
                }
                if (LocalDensity.current.fontScale > 1.35f) Column { options() }
                else Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { options() }
            }
            item {
                Text("وضع البحث الافتراضي", style = MaterialTheme.typography.titleMedium)
                SearchModes(settings.searchMode, model::changeSearchMode)
                TextButton(onClick = onSource) { Text("مصدر النص ومنهج العد") }
            }
            item { TextButton(onClick = { about = true }) { Text("عن التطبيق") } }
            item {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("الخصوصية", style = MaterialTheme.typography.titleMedium)
                    Text("تُحفظ الإشارات والتفضيلات على هذا الجهاز. يعمل المصحف والبحث دون اتصال.")
                    if (bookmarks.isNotEmpty()) {
                        val report = buildString {
                            appendLine("surah,ayah,created_at_utc")
                            bookmarks.forEach {
                                appendLine("${it.surahId},${it.ayahNumber},${java.time.Instant.ofEpochMilli(it.createdAt)}")
                            }
                        }
                        SaveTextButton("تصدير المحفوظات", "محفوظات-إرثي.csv", report, "text/csv")
                    }
                    OutlinedButton(onClick = { confirm = true }) { Text("حذف المحفوظات والتفضيلات") }
                }
            }
        }
    }
    if (about) AlertDialog(
        onDismissRequest = { about = false },
        title = { Text(stringResource(R.string.app_name_arabic)) },
        text = { Text(stringResource(R.string.app_name_english) + "\nقراءة القرآن والبحث والإحصاءات · إرثي") },
        confirmButton = { TextButton(onClick = { about = false }) { Text("إغلاق") } },
    )
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false }, title = { Text("حذف البيانات المحلية؟") },
        text = { Text("ستُزال جميع المحفوظات وتعود التفضيلات إلى قيمها الأصلية.") },
        confirmButton = { TextButton(onClick = { confirm = false; model.clearPersonalData() }) { Text("حذف") } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("إلغاء") } },
    )
}

@Composable
internal fun SaveTextButton(label: String, filename: String, data: String, mime: String = "text/plain") {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var snapshot by rememberSaveable { mutableStateOf<String?>(null) }
    var status by rememberSaveable { mutableStateOf<String?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(mime)) { uri ->
        val text = snapshot
        snapshot = null
        if (uri != null && text != null) scope.launch {
            val saved = withContext(Dispatchers.IO) {
                runCatching {
                    requireNotNull(context.contentResolver.openOutputStream(uri, "wt")).use { it.write(text.toByteArray(Charsets.UTF_8)) }
                }.isSuccess
            }
            status = if (saved) "تم التصدير" else "تعذّر التصدير"
        }
    }
    Column {
        OutlinedButton(enabled = snapshot == null, onClick = {
            status = null
            snapshot = data
            try {
                launcher.launch(filename)
            } catch (_: ActivityNotFoundException) {
                snapshot = null
                status = "منتقي الملفات غير متاح"
            }
        }) { Text(label) }
        status?.let { message ->
            Text(message, Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        }
    }
}
