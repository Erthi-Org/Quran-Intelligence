package org.erthi.quran

import android.view.KeyEvent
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
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.Test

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
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_TAB)
        val jump = compose.onNodeWithText("انتقل")
        jump.assertIsFocused()
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_ENTER)
        compose.onNodeWithText("أدخل رقمًا بين ١ و٧").assertIsDisplayed()
    }
}
