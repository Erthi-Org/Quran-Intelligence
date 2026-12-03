package org.erthi.quran

import android.content.ClipboardManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ReaderFlowTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun homeCountsSearchReaderAndBookmarkWorkTogether() {
        compose.waitUntil(150_000) { compose.onAllNodesWithText("٦٢٣٦").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("٦٢٣٦").assertIsDisplayed()
        compose.onNodeWithText("١١٤").assertIsDisplayed()

        compose.onNodeWithText("ابحث في القرآن الكريم").performTextInput("بسم")
        val searchStart = android.os.SystemClock.elapsedRealtime()
        compose.onNodeWithContentDescription("فتح البحث").performClick()
        compose.waitUntil(40_000) { compose.onAllNodesWithText("٣ آية مطابقة").fetchSemanticsNodes().isNotEmpty() }
        println("ERTHI_FIRST_RESULTS_MS=${android.os.SystemClock.elapsedRealtime() - searchStart}")
        val clickStart = android.os.SystemClock.elapsedRealtime()
        compose.onNodeWithText("الفاتحة · الآية ١").performClick()
        compose.onNodeWithText("الآية ١").assertIsDisplayed()
        compose.onNodeWithContentDescription("سورة الفاتحة، الآية ١").assertIsDisplayed()
        println("ERTHI_NAVIGATION_WITH_COMPOSE_SYNC_MS=${android.os.SystemClock.elapsedRealtime() - clickStart}")
        val savedLabel = "إزالة حفظ الآية ١"
        if (compose.onAllNodes(hasContentDescription(savedLabel)).fetchSemanticsNodes().isNotEmpty()) {
            compose.onNodeWithContentDescription(savedLabel).performClick()
            compose.waitUntil(20_000) { compose.onAllNodes(hasContentDescription(savedLabel)).fetchSemanticsNodes().isEmpty() }
        }
        compose.onNodeWithContentDescription("حفظ الآية ١").performClick()
        compose.waitUntil(20_000) { compose.onAllNodes(hasContentDescription(savedLabel)).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithContentDescription(savedLabel).assertIsDisplayed()
        compose.onNodeWithText("رقم الآية").performTextInput("٧")
        compose.onNodeWithText("رقم الآية").performImeAction()
        compose.onNodeWithText("الآية ٧").assertIsDisplayed()
        compose.onNodeWithContentDescription("نسخ الآية ٧ مع المرجع").performClick()
        compose.runOnIdle {
            val manager = compose.activity.getSystemService(ClipboardManager::class.java)
            val clipboard = manager?.primaryClip?.getItemAt(0)?.text.toString()
            assertTrue(clipboard.contains("[الفاتحة: ٧]"))
            assertTrue(clipboard.contains("https://tanzil.net/"))
        }

        compose.activityRule.scenario.recreate()
        compose.waitUntil(40_000) { compose.onAllNodesWithText("الآية ٧").fetchSemanticsNodes().isNotEmpty() }
        repeat(2) {
            if (compose.onAllNodesWithText("المحفوظات").fetchSemanticsNodes().isEmpty()) {
                compose.onNodeWithContentDescription("رجوع").performClick()
            }
        }
        compose.onNodeWithText("المحفوظات").performClick()
        compose.waitUntil(40_000) { compose.onAllNodesWithText("الفاتحة · الآية ١").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("الفاتحة · الآية ١").performClick()
        compose.onNodeWithContentDescription("سورة الفاتحة، الآية ١").assertIsDisplayed()
        compose.onNodeWithContentDescription(savedLabel).assertIsDisplayed()
    }

    @Test fun surahIndexFiltersByArabicNumberAndName() {
        compose.waitUntil(150_000) { compose.onAllNodesWithText("٦٢٣٦").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("استكشاف").performClick()
        val filter = compose.onNodeWithText("اسم السورة أو رقمها")
        filter.performTextInput("١١٤")
        compose.onNodeWithText("الناس").assertIsDisplayed()
        filter.performTextReplacement("الفاتحة")
        compose.onNodeWithText("الناس").assertDoesNotExist()
        compose.onNodeWithText("١").performClick()
        compose.onNodeWithText("سورة الفاتحة").assertIsDisplayed()
    }
}
