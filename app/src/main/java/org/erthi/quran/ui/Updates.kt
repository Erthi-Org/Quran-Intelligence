package org.erthi.quran.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.erthi.quran.update.AppUpdates
import org.erthi.quran.update.UpdateRelease
import java.io.File

@Composable
internal fun UpdatesScreen() {
    val context = LocalContext.current
    val updates = remember(context) { AppUpdates(context.applicationContext) }
    val installedVersion = remember(updates) { updates.installedName }
    val scope = rememberCoroutineScope()
    var work by remember { mutableStateOf<Job?>(null) }
    var phase by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var release by remember { mutableStateOf<UpdateRelease?>(null) }
    var downloaded by remember { mutableStateOf<File?>(null) }

    fun runUpdate(label: String, failure: String, action: suspend () -> Unit) {
        if (phase != null) return
        phase = label
        message = null
        work = scope.launch {
            try {
                action()
            } catch (cancelled: CancellationException) {
                message = "أُلغي الإجراء."
                throw cancelled
            } catch (_: Exception) {
                message = failure
            } finally {
                phase = null
                work = null
            }
        }
    }

    ReadingWidth {
        LazyColumn(contentPadding = ScreenPadding, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                SectionCard(CardTone.Green, "تحديث إرثي آيات", Icons.Outlined.Download) {
                    Text("الإصدار المثبّت: ${installedVersion}")
                    if (updates.enabled) {
                        Button(enabled = phase == null, onClick = {
                            release = null
                            downloaded = null
                            runUpdate("جارٍ التحقق…", "تعذّر التحقق من التحديث. تحقق من الاتصال وحاول مجددًا.") {
                                release = updates.check()
                                if (release == null) message = "أنت تستخدم أحدث إصدار متاح."
                            }
                        }) { Text("تحقّق من وجود تحديث") }
                    } else {
                        Text("التحديث من داخل التطبيق غير متاح في هذه النسخة.")
                    }
                    phase?.let { active ->
                        Text(active, Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                        LinearProgressIndicator()
                        TextButton(onClick = { work?.cancel() }) { Text("إلغاء") }
                    }
                    message?.let { Text(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
                }
            }
            release?.let { candidate ->
                item {
                    SectionCard(CardTone.Blue, "الإصدار ${candidate.versionName}", Icons.Outlined.Download) {
                        if (candidate.notes.isNotBlank()) Text(candidate.notes)
                        val file = downloaded
                        if (file == null) {
                            Button(enabled = phase == null, onClick = {
                                runUpdate("جارٍ تنزيل التحديث والتحقق منه…", "تعذّر تنزيل الحزمة أو التحقق منها. حاول مجددًا.") {
                                    downloaded = updates.download(candidate)
                                }
                            }) { Text("تنزيل التحديث") }
                        } else {
                            Button(onClick = {
                                if (!file.isFile) {
                                    downloaded = null
                                    message = "لم يعد الملف المحفوظ متاحًا. نزّل التحديث مرة أخرى."
                                } else {
                                    try {
                                        if (updates.installerAllowed) {
                                            context.startActivity(updates.installer(file))
                                        } else {
                                            context.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                                Uri.fromParts("package", context.packageName, null)))
                                            message = "بعد السماح بالتثبيت لهذا التطبيق، ارجع واضغط «تثبيت التحديث»."
                                        }
                                    } catch (_: Exception) {
                                        message = "لم يتمكّن Android من فتح شاشة التثبيت."
                                    }
                                }
                            }) { Text("تثبيت التحديث") }
                        }
                    }
                }
            }
        }
    }
}
