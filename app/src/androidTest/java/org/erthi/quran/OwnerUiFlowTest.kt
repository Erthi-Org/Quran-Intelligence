package org.erthi.quran

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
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

    @Test fun opensUpdatesWithNoChannelConfigured() {
        compose.onNodeWithText("الإعدادات").performClick()
        compose.onNodeWithText("التحديثات").performClick()
        compose.onNodeWithText("تحديث إرثي آيات").assertIsDisplayed()
        compose.onNodeWithText("الإصدار المثبّت", substring = true).assertIsDisplayed()
        compose.onNodeWithText("التحديث من داخل التطبيق غير متاح في هذه النسخة.").assertIsDisplayed()
    }

    @Test fun contactValidatesRequiredFieldsAndKeepsDraftWithoutEndpoint() {
        compose.onNodeWithText("الإعدادات").performClick()
        compose.onNodeWithText("تواصل معنا").performClick()
        val send = compose.onNodeWithText("إرسال")
        send.performClick()
        compose.onNodeWithText("راجع الحقول المطلوبة.").assertIsDisplayed()
        compose.onNodeWithText("البريد الإلكتروني للرد").performScrollTo().performTextInput("test@example.test")
        send.assertIsDisplayed()
        compose.onNodeWithText("الموضوع").performScrollTo().performTextInput("اختبار")
        compose.onNodeWithText("نوع الرسالة · اقتراح").performScrollTo().performClick()
        compose.onNodeWithText("شكوى").performClick()
        compose.onNodeWithText("الرسالة").performScrollTo().performTextInput("رسالة اختبار محلية")
        send.assertIsDisplayed()
        send.performClick()
        compose.waitUntil(15_000) {
            compose.onAllNodesWithText("الإرسال داخل التطبيق غير مفعّل في هذه النسخة.").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("رسالة اختبار محلية").assertIsDisplayed()
        compose.onNodeWithContentDescription("رجوع").assertIsDisplayed()
    }
}
