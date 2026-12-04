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
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.SkipPrevious
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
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
import org.erthi.quran.R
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
    val downloads by model.recitationStorage.status.collectAsStateWithLifecycle()
    val links = LocalUriHandler.current

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (choosing) "تغيير القارئ" else "تلاوة سورة " + surah.name) },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                if (choosing) {
                    choices.forEach { choice ->
                        val label = choice.name + " · " + choice.style
                        TextButton(onClick = {
                            selected = choice.id
                            foundationConsent = null
                            model.preferRecording(choice.id)
                            choosing = false
                            val active = model.recitationPlayer.playback.value
                            if (active != null && active.plan.surah.id == surah.id &&
                                active.plan.recording.id != choice.id && active.phase != PlaybackPhase.FINISHED
                            ) {
                                val anchor = active.track.reference ?: reference
                                val mode = if (active.plan.mode == ListeningMode.AYAH) ListeningMode.AYAH
                                    else ListeningMode.FROM_AYAH
                                model.recitationPlayer.stop()
                                if (!choice.requiresFoundationConsent) choice.plan(surah, anchor, mode)?.let {
                                    model.recitationPlayer.play(it)
                                    onDismiss()
                                }
                            }
                        }) { Text(label) }
                    }
                } else {
                    recording?.let {
                        Text(it.name + " · " + it.style, style = MaterialTheme.typography.titleMedium)
                        if (it.tradition.isNotBlank()) Text(it.tradition)
                    }
                    if (chapter == null) {
                        Text(if (choices.isEmpty()) "لا توجد تسجيلات معتمدة لهذه السورة."
                            else "لا يتوفر تسجيل القارئ المختار لهذه السورة.")
                    }
                    if (foundation) {
                        Text("عند طلب التشغيل يتلقى Quran Foundation عنوان الاتصال ومرجع ملف التلاوة.")
                        FilterChip(foundationConsent == recording.id, {
                            foundationConsent = if (foundationConsent == recording.id) null else recording.id
                        }, { Text("أوافق على اتصال البث لهذا القارئ") }, modifier = Modifier.testTag("foundation-consent"))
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
                    if (choices.isNotEmpty()) {
                        TextButton(onClick = { choosing = true }) { Text("تغيير القارئ") }
                    }
                    chapter?.let {
                        if (foundation) Text("بث عبر الإنترنت · التنزيل غير مفعّل لهذا المصدر")
                        Text(it.rights.publisher)
                        TextButton(onClick = { links.openUri(it.rights.evidence) }) { Text("مصدر التسجيل") }
                        TextButton(onClick = { links.openUri(it.rights.licenceUrl) }) { Text(it.rights.licence) }
                        val full = it.full
                        val size = full?.size
                        if (full != null && isBundledRecording(full)) {
                            Text("السورة متاحة دون اتصال ضمن التطبيق")
                        } else if (full != null && size != null && it.rights.allowsDownload) {
                            val relevant = downloads?.takeIf { state -> state.audio == full }
                            val active = downloads?.progress?.let { percent -> percent < 100 } == true
                            Text(arNumber((size / 1024).toInt()) + " كيلوبايت")
                            if (relevant?.failed == true) {
                                Text("تعذّر حفظ السورة. تحقق من الاتصال أو مساحة التخزين.")
                            }
                            if (active && relevant?.progress != null) {
                                Text("التنزيل " + arNumber(relevant.progress) + "٪")
                                TextButton(onClick = model.recitationStorage::cancel) { Text("إلغاء التنزيل") }
                            } else if (model.recitationStorage.localFile(full) != null) {
                                Text("متاحة للاستماع دون اتصال")
                                TextButton(onClick = { model.recitationStorage.delete(full) }) {
                                    Text("حذف التنزيل")
                                }
                            } else {
                                TextButton(enabled = !active, onClick = { model.recitationStorage.start(full) }) {
                                    Text("تنزيل السورة للاستماع دون اتصال")
                                }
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
    Surface(tonalElevation = 3.dp, modifier = Modifier.fillMaxWidth()) {
        Column((if (aboveTabs) Modifier else Modifier.navigationBarsPadding())
            .padding(horizontal = 12.dp, vertical = 4.dp)) {
            Text(stringResource(R.string.app_name_arabic) + " · " + playback.plan.recording.name +
                " · " + playback.plan.recording.style, Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleSmall)
            val verse = playback.track.reference?.let { " · الآية " + arNumber(it.verse) }.orEmpty()
            Text("سورة " + playback.plan.surah.name + verse)
            Text(status, if (playback.phase == PlaybackPhase.FAILED) {
                Modifier.semantics { liveRegion = LiveRegionMode.Polite }
            } else Modifier, style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.Start) {
                if (playback.plan.tracks.size > 1) {
                    IconButton(enabled = playback.index > 0, onClick = { player.skip(-1) }) {
                        Icon(Icons.Outlined.SkipPrevious, "الآية السابقة")
                    }
                }
                if (playback.phase == PlaybackPhase.PLAYING || playback.phase == PlaybackPhase.LOADING) {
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
                if (playback.plan.tracks.size > 1) {
                    IconButton(enabled = playback.index < playback.plan.tracks.lastIndex, onClick = { player.skip(1) }) {
                        Icon(Icons.Outlined.SkipNext, "الآية التالية")
                    }
                }
            }
        }
    }
}
