package org.erthi.quran.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MailOutline
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import java.util.UUID
import org.erthi.quran.R
import org.erthi.quran.data.SupportDraft
import org.erthi.quran.data.SupportResult
import org.erthi.quran.data.sendSupport
import org.erthi.quran.data.supportTypes
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

internal const val PolicyRoot = "https://github.com/Erthi-Org/Quran-Intelligence/blob/feature/android-mvp-foundation/docs/"
private const val SupportEmail = "admin@erthi.org"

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
    val endpoint = stringResource(R.string.support_endpoint)
    val scope = rememberCoroutineScope()
    var name by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    var choosingType by remember { mutableStateOf(false) }
    var kind by rememberSaveable { mutableStateOf("idea") }
    var subject by rememberSaveable { mutableStateOf("") }
    var message by rememberSaveable { mutableStateOf("") }
    var submitted by rememberSaveable { mutableStateOf(false) }
    var requestId by rememberSaveable { mutableStateOf("") }
    var requestBody by rememberSaveable { mutableStateOf("") }
    var status by rememberSaveable { mutableStateOf<String?>(null) }
    var sending by remember { mutableStateOf(false) }
    var accepted by rememberSaveable { mutableStateOf(false) }
    val draft = SupportDraft(name, email, kind, subject, message)
    val errors = if (submitted) draft.errors() else emptyMap()
    fun edit() { status = null; accepted = false }
    fun submit() {
        if (sending || accepted) return
        submitted = true
        if (draft.errors().isNotEmpty()) return
        val body = draft.encode()
        if (requestBody != body || requestId.isEmpty()) {
            requestBody = body
            requestId = UUID.randomUUID().toString()
        }
        val id = requestId
        sending = true
        status = "جارٍ الإرسال…"
        scope.launch {
            try {
                val result = withContext(Dispatchers.IO) { sendSupport(endpoint, draft, id) }
                accepted = result == SupportResult.ACCEPTED
                status = when (result) {
                    SupportResult.ACCEPTED -> "قبلت خدمة الدعم رسالتك."
                    SupportResult.UNCONFIGURED -> "الإرسال داخل التطبيق غير مفعّل في هذه النسخة."
                    SupportResult.REJECTED -> "تعذّر قبول الرسالة. راجع الحقول ثم أعد المحاولة."
                    SupportResult.THROTTLED -> "محاولات كثيرة. أعد المحاولة لاحقًا."
                    SupportResult.UNAVAILABLE -> "تعذّر الاتصال بخدمة الدعم. بقيت المسودة متاحة لإعادة المحاولة."
                }
            } finally {
                sending = false
            }
        }
    }
    ReadingWidth {
        Column(Modifier.fillMaxSize().imePadding()) {
            LazyColumn(Modifier.weight(1f), contentPadding = ScreenPadding,
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    SectionCard(CardTone.Blue, "رسالة إلى الدعم", Icons.Outlined.MailOutline) {
                        Text("يُستخدم بريدك الإلكتروني للرد على طلبك.")
                        if (endpoint.isEmpty()) Text("الإرسال غير مفعّل في هذه النسخة. بريد الدعم $SupportEmail")
                        ContactField("الاسم · اختياري", name, 100, !sending) { name = it; edit() }
                        ContactField("البريد الإلكتروني للرد", email, 254, !sending, errors["email"], KeyboardType.Email) {
                            email = it; edit()
                        }
                        ContactField("الموضوع", subject, 140, !sending, errors["subject"]) { subject = it; edit() }
                        Box {
                            OutlinedButton(enabled = !sending, onClick = { choosingType = true }) {
                                Text("نوع الرسالة · ${supportTypes.getValue(kind)}")
                            }
                            DropdownMenu(expanded = choosingType, onDismissRequest = { choosingType = false }) {
                                supportTypes.forEach { (value, label) ->
                                    DropdownMenuItem(text = { Text(label) }, onClick = {
                                        kind = value
                                        choosingType = false
                                        edit()
                                    })
                                }
                            }
                        }
                        ContactField("الرسالة", message, 3000, !sending, errors["message"], lines = 4) { message = it; edit() }
                    }
                }
            }
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
                status?.let { Text(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
                if (errors.isNotEmpty()) Text("راجع الحقول المطلوبة.", Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                OutlinedButton(onClick = ::submit, enabled = !sending && !accepted,
                    modifier = Modifier.align(Alignment.End)) { Text("إرسال") }
            }
        }
    }
}

@Composable
private fun ContactField(
    label: String, value: String, limit: Int, enabled: Boolean,
    error: String? = null, keyboard: KeyboardType = KeyboardType.Text, lines: Int = 1,
    onValue: (String) -> Unit,
) {
    OutlinedTextField(value, { if (it.length <= limit) onValue(it) }, Modifier.fillMaxWidth(),
        enabled = enabled, label = { Text(label) }, isError = error != null,
        supportingText = error?.let { { Text(it) } }, singleLine = lines == 1, minLines = lines,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard))
}
