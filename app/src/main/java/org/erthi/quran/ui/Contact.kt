package org.erthi.quran.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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

internal const val PolicyRoot = "https://github.com/Erthi-Org/Quran-Intelligence/blob/feature/android-mvp-foundation/docs/"
private const val SupportEmail = "admin@erthi.org"
private const val MessageLimit = 3000
private val messageTypes = listOf("مقترح", "شكوى", "استفسار")

@Composable
internal fun AboutScreen(onContact: () -> Unit) {
    val context = LocalContext.current
    val uri = LocalUriHandler.current
    val version = remember(context) {
        @Suppress("DEPRECATION")
        context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
    }
    ReadingWidth {
        LazyColumn(contentPadding = ScreenPadding, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Text("إرثي آيات", Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
                Text("Erthi Ayat · الإصدار ${version}")
                Text("تطبيق لقراءة القرآن والبحث فيه واستكشاف إحصاءاته دون اتصال. تطوّر إرثي برمجيات إسلامية مفتوحة المصدر لتيسير الوصول إلى المعرفة.")
            }
            item {
                TextButton(onClick = { uri.openUri("https://erthi.org/") }) { Text("موقع إرثي الرسمي") }
                TextButton(onClick = { uri.openUri("https://github.com/Erthi-Org/Quran-Intelligence") }) {
                    Text("مستودع إرثي آيات")
                }
                TextButton(onClick = { uri.openUri(PolicyRoot + "PRIVACY.md") }) { Text("سياسة الخصوصية") }
                TextButton(onClick = { uri.openUri(PolicyRoot + "TERMS_OF_USE.md") }) { Text("شروط الاستخدام") }
                Text(SupportEmail)
                OutlinedButton(onClick = onContact) { Text("تواصل معنا") }
            }
        }
    }
}

@Composable
internal fun ContactScreen() {
    val context = LocalContext.current
    var type by rememberSaveable { mutableStateOf(messageTypes.first()) }
    var message by rememberSaveable { mutableStateOf("") }
    var reviewing by rememberSaveable { mutableStateOf(false) }
    var status by rememberSaveable { mutableStateOf<String?>(null) }
    ReadingWidth {
        LazyColumn(contentPadding = ScreenPadding, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { Text("البريد المعتمد لدى إرثي · $SupportEmail") }
            if (reviewing) {
                item {
                    Text("مراجعة الرسالة", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
                    Text(type, style = MaterialTheme.typography.titleMedium)
                    Text(message.trim())
                }
                item {
                    OutlinedButton(onClick = {
                        val subject = Uri.encode("إرثي آيات · $type")
                        val body = Uri.encode(message.trim())
                        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$SupportEmail?subject=$subject&body=$body"))
                        status = try {
                            context.startActivity(intent)
                            "فُتحت المسودة في تطبيق البريد. راجعها وأرسلها من هناك."
                        } catch (_: ActivityNotFoundException) {
                            "لا يوجد تطبيق بريد لفتح المسودة. يمكنك نسخ الرسالة وإرسالها إلى البريد المعروض."
                        }
                    }) { Text("فتح المسودة في تطبيق البريد") }
                    TextButton(onClick = { copyText(context, type, message.trim()); status = "نُسخ نص الرسالة." }) {
                        Text("نسخ الرسالة")
                    }
                    TextButton(onClick = { reviewing = false; status = null }) { Text("تعديل الرسالة") }
                }
            } else {
                item {
                    Column {
                        Text("نوع الرسالة", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
                        messageTypes.forEach { option ->
                            FilterChip(type == option, { type = option }, { Text(option) })
                        }
                    }
                }
                item {
                    OutlinedTextField(message, { if (it.length <= MessageLimit) message = it },
                        Modifier.fillMaxWidth(), label = { Text("الرسالة") }, minLines = 4)
                    Text("تُسلّم المسودة إلى تطبيق البريد بعد مراجعتك وموافقتك.")
                    OutlinedButton(enabled = message.isNotBlank(), onClick = { reviewing = true }) { Text("مراجعة الرسالة") }
                }
            }
            status?.let { item { Text(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }) } }
        }
    }
}
