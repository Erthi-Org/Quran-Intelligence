package org.erthi.quran

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.platform.app.InstrumentationRegistry
import java.util.concurrent.atomic.AtomicReference
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

class OwnerUiFlowTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun compactHomeOpensStatisticsAndSource() {
        compose.waitUntil(150_000) { compose.onAllNodesWithText("٦٢٣٦").fetchSemanticsNodes().isNotEmpty() }
        listOf("البحث القرآني", "إحصاءات القرآن", "الكلمات والجذور", "المقارنات").forEach {
            compose.onAllNodesWithText(it)[0].assertIsDisplayed()
        }
        compose.onNodeWithText("إحصاءات القرآن").performClick()
        compose.onNodeWithText("٦٢٣٦ آية · ٧٧٤٣٣ كلمة · ٣٢٥٣٨٦ حرف").assertIsDisplayed()
        compose.onNodeWithText("السور").assertIsDisplayed()
        compose.onNodeWithText("تكرار كلمة").performClick()
        compose.onNodeWithText("احسب التكرار").assertIsDisplayed()
        compose.onNodeWithText("المصدر وطريقة الحساب").performClick()
        compose.onNodeWithText("صيغة الأصل · UTF-8 · رقم السورة | رقم الآية | النص العثماني").assertIsDisplayed()
    }

    @Test fun verifiedContactAllowsLocalReviewWithoutSending() {
        compose.onNodeWithText("الإعدادات").performClick()
        compose.onNodeWithText("عنّا").performClick()
        compose.onNodeWithText("admin@erthi.org").assertIsDisplayed()
        compose.onNodeWithText("تواصل معنا").performClick()
        compose.onNodeWithText("شكوى").performClick()
        compose.onNodeWithText("الرسالة").performTextInput("رسالة اختبار محلية")
        compose.onNodeWithText("مراجعة الرسالة").performClick()
        compose.onNodeWithText("مراجعة الرسالة").assertIsDisplayed()
        compose.onNodeWithText("رسالة اختبار محلية").assertIsDisplayed()
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val captured = AtomicReference<Intent>()
        val monitor = object : Instrumentation.ActivityMonitor() {
            override fun onStartActivity(intent: Intent): Instrumentation.ActivityResult? {
                if (intent.action != Intent.ACTION_SENDTO) return null
                captured.set(Intent(intent))
                return Instrumentation.ActivityResult(Activity.RESULT_CANCELED, null)
            }
        }
        instrumentation.addMonitor(monitor)
        try {
            compose.onNodeWithText("فتح المسودة في تطبيق البريد").performClick()
            compose.waitUntil(20_000) { captured.get() != null }
            val draft = requireNotNull(captured.get())
            assertEquals("mailto:admin@erthi.org?subject=إرثي آيات · شكوى&body=رسالة اختبار محلية",
                Uri.decode(draft.dataString))
            assertNull(draft.clipData)
            assertNull(draft.extras)
            compose.onNodeWithText("فُتحت المسودة في تطبيق البريد. راجعها وأرسلها من هناك.").assertIsDisplayed()
        } finally {
            instrumentation.removeMonitor(monitor)
        }
        compose.onNodeWithText("تعديل الرسالة").performClick()
        compose.onNodeWithText("رسالة اختبار محلية").assertIsDisplayed()
        compose.onNodeWithContentDescription("رجوع").assertIsDisplayed()
    }
}
