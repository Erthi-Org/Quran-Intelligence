package org.erthi.quran.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.SkipPrevious
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.erthi.quran.QuranViewModel
import org.erthi.quran.audio.LibraryPhase
import org.erthi.quran.audio.offlineChapters
import org.erthi.quran.audio.Playback
import org.erthi.quran.audio.PlaybackPhase
import org.erthi.quran.audio.fetchFoundationTimings
import org.erthi.quran.audio.foundationRecordings
import org.erthi.quran.audio.isBundledRecording
import org.erthi.quran.audio.licensedRecordings
import org.erthi.quran.audio.requiresFoundationConsent
import org.erthi.quran.core.AyahRef
import org.erthi.quran.core.ListeningMode
import org.erthi.quran.core.ReciterRecording
import org.erthi.quran.core.Surah

@Composable
internal fun RecitationDialog(
    model: QuranViewModel,
    surah: Surah,
    reference: AyahRef,
    preferred: String?,
    chapterEntry: Boolean,
    onDismiss: () -> Unit,
) {
    val recordings = remember(surah) { licensedRecordings + foundationRecordings(listOf(surah)) }
    val choices = recordings.filter { it.chapters[surah.id]?.verseCount == surah.verseCount }
    var selected by rememberSaveable { mutableStateOf(preferred) }
    var choosing by rememberSaveable { mutableStateOf(false) }
    var foundationConsent by rememberSaveable { mutableStateOf<String?>(null) }
    val recording = recordings.firstOrNull { it.id == selected }
        ?: choices.firstOrNull { it.chapters[surah.id]?.full?.let(::isBundledRecording) == true }
        ?: choices.firstOrNull()
    val chapter = recording?.chapters?.get(surah.id)?.takeIf { it.verseCount == surah.verseCount }
    val foundation = recording?.requiresFoundationConsent == true
    val allowedToPlay = !foundation || foundationConsent == recording.id
    val scope = rememberCoroutineScope()
    var timing by remember(recording?.id, surah.id) { mutableStateOf<ReciterRecording?>(null) }
    var timingBusy by remember(recording?.id, surah.id) { mutableStateOf(false) }
    var timingFailed by remember(recording?.id, surah.id) { mutableStateOf(false) }
    val timedRecording = timing?.takeIf { it.id == recording?.id }
    val effective = timedRecording ?: recording
    val archive = model.recitationLibrary
    val downloads by archive.progress.collectAsStateWithLifecycle()
    val cellular by archive.allowCellular.collectAsStateWithLifecycle()
    val links = LocalUriHandler.current

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (choosing) "تغيير القارئ" else "تلاوة سورة " + surah.name) },
        text = {
            val scroll = key(choosing) { rememberScrollState() }
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(scroll), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                if (choosing) {
                    choices.forEach { choice ->
                        val label = choice.name + " · " + choice.style
                        val library = offlineChapters(choice)
                        val capability = when {
                            library.isNotEmpty() -> "تنزيل ${arNumber(library.size)} سورة · ${sizeLabel(library.values.sumOf { it.size ?: 0 })}"
                            else -> "متاح للبث"
                        } + if (choice.chapters[surah.id]?.verses?.isNotEmpty() == true ||
                            choice.chapters[surah.id]?.timings?.isNotEmpty() == true) " · استماع لآية" else ""
                        ActionCard(CardTone.Blue, label, Icons.Outlined.Headphones, capability) {
                            val changed = recording?.id != choice.id
                            selected = choice.id
                            if (changed) foundationConsent = null
                            model.preferRecording(choice.id)
                            choosing = false
                            if (library.isNotEmpty() && library.values.any {
                                    !isBundledRecording(it) && model.recitationStorage.localFile(it) == null
                                }) archive.start(choice, surah.id)
                            val active = model.recitationPlayer.playback.value
                            if (active != null && active.plan.surah.id == surah.id && active.plan.recording.id != choice.id) {
                                val anchor = active.track.reference ?: reference
                                val mode = active.plan.mode
                                model.recitationPlayer.stop()
                                if (!choice.requiresFoundationConsent) choice.plan(surah, anchor, mode)?.let {
                                    model.recitationPlayer.play(it)
                                }
                            }
                        }
                    }
                } else {
                    recording?.let {
                        SectionCard(CardTone.Green, "القارئ الحالي", Icons.Outlined.Person) {
                            Text(it.name + " · " + it.style, style = MaterialTheme.typography.titleMedium)
                            if (it.tradition.isNotBlank()) Text(it.tradition)
                            Text(if (foundation) "متاح للبث" else if (offlineChapters(it).isNotEmpty()) "متاح دون اتصال للسور المكتملة" else "متاح للبث")
                        }
                    }
                    if (choices.isNotEmpty()) ActionCard(CardTone.Blue, "اختر القارئ", Icons.Outlined.Headphones) { choosing = true }
                    if (chapter == null) {
                        Text(if (choices.isEmpty()) "لا توجد تسجيلات معتمدة لهذه السورة."
                            else "لا يتوفر تسجيل القارئ المختار لهذه السورة.")
                    }
                    if (foundation) {
                        Text("عند طلب التشغيل يتلقى Quran Foundation عنوان الاتصال ومرجع ملف التلاوة.")
                        FilterChip(foundationConsent == recording.id, {
                            foundationConsent = if (foundationConsent == recording.id) null else recording.id
                        }, { Text("أوافق على اتصال البث لهذا القارئ") }, modifier = Modifier.testTag("foundation-consent"))
                        TextButton(onClick = {
                            val choice = requireNotNull(recording)
                            val plan = choice.plan(surah, reference, if (chapterEntry) ListeningMode.SURAH else ListeningMode.FROM_AYAH)
                                ?: choice.plan(surah, reference, ListeningMode.SURAH)
                            if (plan != null) {
                                foundationConsent = choice.id
                                model.preferRecording(choice.id)
                                model.recitationPlayer.play(plan)
                                onDismiss()
                            }
                        }) { Text("أوافق وأشغّل") }
                        TextButton(onClick = { links.openUri(PolicyRoot + "PRIVACY.md") }) {
                            Text("خصوصية البث")
                        }
                    }
                    if (foundation && chapter?.full != null && !chapterEntry && timedRecording == null) {
                        TextButton(modifier = Modifier.testTag("foundation-timing"), enabled = allowedToPlay && !timingBusy, onClick = {
                            timingBusy = true
                            timingFailed = false
                            scope.launch {
                                try {
                                    timing = withContext(Dispatchers.IO) { fetchFoundationTimings(recording, surah) }
                                } catch (error: CancellationException) {
                                    throw error
                                } catch (_: Exception) {
                                    timingFailed = true
                                } finally {
                                    timingBusy = false
                                }
                            }
                        }) { Text(if (timingBusy) "جارٍ التحقق من توقيت الآيات…" else "تحميل توقيت الآيات") }
                        if (timingFailed) {
                            Text("تعذّر التحقق من التوقيت. يمكنك تشغيل السورة كاملة أو إعادة المحاولة.",
                                Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                        }
                    }
                    val modes = if (chapterEntry) listOf(ListeningMode.SURAH)
                        else listOf(ListeningMode.AYAH, ListeningMode.FROM_AYAH, ListeningMode.SURAH)
                    modes.forEach { mode ->
                        val plan = effective?.plan(surah, reference, mode)
                        val label = when (mode) {
                            ListeningMode.AYAH -> "استمع لهذه الآية"
                            ListeningMode.FROM_AYAH -> "استمع من هذه الآية إلى نهاية السورة"
                            ListeningMode.SURAH -> "استمع للسورة كاملة"
                        }
                        TextButton(modifier = Modifier.testTag("recitation-" + mode.name), enabled = plan != null && allowedToPlay, onClick = {
                            plan?.let {
                                model.preferRecording(it.recording.id)
                                model.recitationPlayer.play(it)
                                onDismiss()
                            }
                        }) { Text(label) }
                    }
                    if (chapter != null && !chapterEntry &&
                        effective?.plan(surah, reference, ListeningMode.AYAH) == null
                    ) Text("التشغيل من آية محددة يتطلب ملف آية أو توقيتًا معتمدًا.")
                    chapter?.let {
                        Text(it.rights.publisher)
                        TextButton(onClick = { links.openUri(it.rights.evidence) }) { Text("مصدر التسجيل") }
                        TextButton(onClick = { links.openUri(it.rights.licenceUrl) }) { Text(it.rights.licence) }
                    }
                    val selectedRecording = recording
                    val transfer = selectedRecording?.let { downloads[it.id] }
                    if (selectedRecording != null && transfer != null) {
                        SectionCard(CardTone.Sand, "مكتبة التنزيل", Icons.Outlined.Download) {
                            val label = when (transfer.phase) {
                                LibraryPhase.IDLE -> "جاهز للتنزيل"
                                LibraryPhase.WAITING -> if (cellular) "بانتظار اتصال" else "بانتظار Wi-Fi"
                                LibraryPhase.DOWNLOADING -> "جارٍ التنزيل"
                                LibraryPhase.PAUSED -> "التنزيل متوقف مؤقتًا"
                                LibraryPhase.RETRY -> "تعذّر الاتصال. سيُستأنف التنزيل عند توفر الشبكة."
                                LibraryPhase.SPACE -> "مساحة التخزين غير كافية"
                                LibraryPhase.COMPLETE -> "مكتمل · متاح دون اتصال"
                            }
                            Text(label, Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                            Text("${arNumber(transfer.completed)} من ${arNumber(transfer.total)} سور · ${sizeLabel(transfer.bytes)} من ${sizeLabel(transfer.size)}")
                            LinearProgressIndicator(progress = {
                                if (transfer.size > 0) transfer.bytes.toFloat() / transfer.size else 0f
                            }, modifier = Modifier.fillMaxWidth())
                            if (transfer.phase in listOf(LibraryPhase.WAITING, LibraryPhase.DOWNLOADING, LibraryPhase.RETRY)) {
                                TextButton(onClick = { archive.pause(selectedRecording) }) { Text("إيقاف مؤقت") }
                                TextButton(onClick = { archive.cancel(selectedRecording) }) { Text("إلغاء التنزيل") }
                            } else if (transfer.phase != LibraryPhase.COMPLETE) {
                                TextButton(onClick = { archive.start(selectedRecording, surah.id) }) { Text("استئناف التنزيل") }
                            }
                            if (transfer.completed > 0 && offlineChapters(selectedRecording).values.any {
                                    !isBundledRecording(it) && model.recitationStorage.localFile(it) != null
                                }) {
                                TextButton(onClick = { archive.delete(selectedRecording) }) { Text("حذف تنزيلات هذا القارئ") }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { if (choosing) choosing = false else onDismiss() }) {
                Text(if (choosing) "رجوع" else "إغلاق")
            }
        },
    )
}

@Composable
internal fun RecitationBar(model: QuranViewModel, playback: Playback, aboveTabs: Boolean) {
    val player = model.recitationPlayer
    val status = when (playback.phase) {
        PlaybackPhase.LOADING -> "جارٍ تجهيز التلاوة"
        PlaybackPhase.PLAYING -> "التلاوة قيد التشغيل"
        PlaybackPhase.PAUSED -> "التلاوة متوقفة مؤقتًا"
        PlaybackPhase.FINISHED -> "انتهت التلاوة"
        PlaybackPhase.FAILED -> "تعذّر تشغيل هذا التسجيل. تحقق من الاتصال وأعد المحاولة."
    }
    var expanded by rememberSaveable { mutableStateOf(false) }
    val active = playback.phase == PlaybackPhase.PLAYING || playback.phase == PlaybackPhase.LOADING
    Surface(tonalElevation = 3.dp, modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceVariant) {
        Column((if (aboveTabs) Modifier else Modifier.navigationBarsPadding()).padding(horizontal = 8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(playback.plan.recording.name + " · " + playback.plan.surah.name,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.titleSmall)
                    Text(status, Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        maxLines = if (expanded) 3 else 1, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.labelSmall)
                }
                if (active) {
                    IconButton(onClick = player::pause) { Icon(Icons.Outlined.Pause, "إيقاف التلاوة مؤقتًا") }
                } else {
                    val action = when (playback.phase) {
                        PlaybackPhase.FAILED -> "إعادة محاولة التلاوة"
                        PlaybackPhase.FINISHED -> "استمع مرة أخرى"
                        else -> "استئناف التلاوة"
                    }
                    IconButton(onClick = player::resume) { Icon(Icons.Outlined.PlayArrow, action) }
                }
                IconButton(onClick = player::stop) { Icon(Icons.Outlined.Stop, "إيقاف التلاوة") }
                IconButton(onClick = { expanded = !expanded }) {
                    Icon(if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                        if (expanded) "طي مشغّل التلاوة" else "توسيع مشغّل التلاوة")
                }
            }
            if (expanded) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                val verse = playback.track.reference?.let { " · الآية " + arNumber(it.verse) }.orEmpty()
                Text(playback.plan.recording.style + verse, Modifier.weight(1f))
                if (playback.plan.tracks.size > 1) {
                    IconButton(enabled = playback.index > 0, onClick = { player.skip(-1) }) {
                        Icon(Icons.Outlined.SkipPrevious, "الآية السابقة")
                    }
                    IconButton(enabled = playback.index < playback.plan.tracks.lastIndex, onClick = { player.skip(1) }) {
                        Icon(Icons.Outlined.SkipNext, "الآية التالية")
                    }
                }
            }
        }
    }
}

private fun sizeLabel(bytes: Long) = if (bytes < 1024 * 1024L) "${arNumber((bytes / 1024).toInt())} كيلوبايت"
    else "${arNumber((bytes / (1024 * 1024)).toInt())} ميغابايت"
