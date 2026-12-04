package org.erthi.quran

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import org.junit.Rule
import org.junit.Test

class StudyFlowTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun morphologySearchOpensTheSameVerseAndReportsRootsAndForms() {
        awaitText("٦٢٣٦")
        compose.onAllNodesWithText("الكلمات والجذور")[0].performClick()
        compose.onNodeWithText("الكلمة").performTextInput("نَعْبُدُ")
        compose.waitUntil(150_000) {
            compose.onAllNodesWithText("جارٍ تحميل الفهرس المحلي…").fetchSemanticsNodes().isEmpty()
        }
        compose.onNodeWithText("الكلمة").performImeAction()
        awaitText("الجذور المسجّلة · عبد")
        compose.onNodeWithText("الجذور المسجّلة · عبد").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("الفاتحة · الآية ٥").performScrollTo().performClick()
        compose.onNodeWithContentDescription("سورة الفاتحة، الآية ٥").assertIsDisplayed()
        compose.onNodeWithContentDescription("تفسير الآية ٥").performScrollTo().performClick()
        awaitText("نطلب العون", substring = true)
        compose.onNodeWithText("المختصر في تفسير القرآن الكريم").assertIsDisplayed()
        compose.onNodeWithContentDescription("رجوع").performClick()
        compose.onNodeWithContentDescription("سورة الفاتحة، الآية ٥").assertIsDisplayed()
        compose.onNodeWithContentDescription("رجوع").performClick()
        compose.onNodeWithText("بحث بجذر").performClick()
        compose.onNodeWithText("الجذر").performTextReplacement("رَحِم")
        compose.onNodeWithText("الجذر").performImeAction()
        awaitText("الصيغ وعدد ورودها")
        compose.onNodeWithText("الآيات").performScrollTo().performClick()
        compose.onNodeWithText("الفاتحة · الآية ١").performScrollTo().assertIsDisplayed()
    }

    @Test fun studyHubSupportsTafsirBrowseHadithSearchAndDhikrCounter() {
        awaitText("٦٢٣٦")
        compose.onNodeWithText("زاد المسلم").performClick()
        compose.onNodeWithText("التفسير").performClick()
        compose.onNodeWithText("اسم السورة أو رقمها").performTextInput("الإخلاص")
        compose.onNodeWithText("١١٢").performClick()
        compose.onNodeWithText("الآية ١").performClick()
        compose.onNodeWithText("الإخلاص · الآية ١").assertIsDisplayed()
        awaitText("المنفرد بالألوهية", substring = true)
        repeat(3) { compose.onNodeWithContentDescription("رجوع").performClick() }
        compose.onNodeWithText("الأحاديث القدسية").performClick()
        compose.onNodeWithText("ابحث في الأحاديث القدسية").performTextInput("الظلم")
        awaitText("تحريم الظلم")
        compose.onNodeWithText("تحريم الظلم").performScrollTo().assertIsDisplayed()
        compose.onNodeWithContentDescription("رجوع").performClick()
        compose.onNodeWithText("الأذكار").performClick()
        awaitText("سيّد الاستغفار")
        compose.onNodeWithText("بعد الصلاة").performScrollTo().performClick()
        compose.onNodeWithTag("dhikr-counter:صحيح مسلم 597a").performScrollTo().performClick()
        compose.onNodeWithText("سجّل تكرارًا").performScrollTo().performClick()
        compose.onNodeWithText("العدد · ١ من ٣٣").performScrollTo().assertIsDisplayed()
        compose.activityRule.scenario.recreate()
        compose.onNodeWithTag("dhikr-list").performScrollToIndex(0)
        awaitText("أكمل من حيث توقفت")
        compose.onNodeWithText("أكمل من حيث توقفت").performScrollTo().performClick()
        if (compose.onAllNodesWithText("العدد · ١ من ٣٣").fetchSemanticsNodes().isEmpty()) {
            compose.onNodeWithTag("dhikr-counter:صحيح مسلم 597a").performScrollTo().performClick()
        }
        compose.onNodeWithText("العدد · ١ من ٣٣").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("إعادة ضبط العدّاد").performScrollTo().performClick()
        compose.onNodeWithText("العدد · ٠ من ٣٣").performScrollTo().assertIsDisplayed()
    }

    private fun awaitText(text: String, substring: Boolean = false) {
        compose.waitUntil(150_000) { compose.onAllNodesWithText(text, substring).fetchSemanticsNodes().isNotEmpty() }
    }
}
