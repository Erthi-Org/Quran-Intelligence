package org.erthi.quran

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import org.junit.Rule
import org.junit.Test

@OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)
class ReaderAccessibilityTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun readerExposesHeadingsAndSupportsTabFromTheVerseField() {
        compose.waitUntil(150_000) { compose.onAllNodesWithText("٦٢٣٦").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("استكشاف").performClick()
        compose.onNodeWithText("الفاتحة").performClick()
        val heading = SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)
        compose.onNodeWithText("سورة الفاتحة").assert(heading)
        compose.onNodeWithText("الآية ١").assert(heading)
        compose.onNodeWithContentDescription("نسخ الآية ١ مع المرجع").assertIsDisplayed()
        val verse = compose.onNodeWithText("رقم الآية")
        verse.performClick()
        verse.assertIsFocused()
        verse.performKeyInput { pressKey(Key.Tab) }
        val jump = compose.onNodeWithText("انتقل")
        jump.assertIsFocused()
        jump.performKeyInput { pressKey(Key.Enter) }
        compose.onNodeWithText("أدخل رقمًا بين ١ و٧").assertIsDisplayed()
    }
}
