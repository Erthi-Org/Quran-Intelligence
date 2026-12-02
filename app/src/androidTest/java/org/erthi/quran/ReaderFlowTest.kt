package org.erthi.quran

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import org.junit.Rule
import org.junit.Test

class ReaderFlowTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun homeCountsSearchReaderAndBookmarkWorkTogether() {
        compose.waitUntil(150_000) { compose.onAllNodesWithText("٦٢٣٦").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("٦٢٣٦").assertIsDisplayed()
        compose.onNodeWithText("١١٤").assertIsDisplayed()

        compose.onNodeWithText("ابحث في القرآن الكريم").performTextInput("بسم")
        compose.onNodeWithContentDescription("فتح البحث").performClick()
        compose.waitUntil(40_000) { compose.onAllNodesWithText("٣ آية مطابقة").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("الفاتحة · الآية ١").performClick()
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
    }
}
