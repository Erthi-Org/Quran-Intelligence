package org.erthi.quran

import android.app.Activity
import android.app.Instrumentation
import android.content.ContentValues
import android.content.Intent
import android.content.pm.PackageManager
import android.net.TrafficStats
import android.net.Uri
import android.provider.MediaStore
import java.io.FileNotFoundException
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import org.junit.Assume.assumeTrue
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.After
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test

@android.annotation.TargetApi(29)
class PrivacyFlowTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun settingsAndBookmarkExportAreLocalAndResettable() {
        assumeTrue(android.os.Build.VERSION.SDK_INT >= 29)
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val uid = context.applicationInfo.uid
        val networkBefore = traffic(uid)
        assertEquals(PackageManager.PERMISSION_GRANTED, context.checkSelfPermission("android.permission.INTERNET"))
        compose.waitUntil(150_000) { compose.onAllNodesWithText("٦٢٣٦").fetchSemanticsNodes().isNotEmpty() }

        compose.onNodeWithText("استكشاف").performClick()
        compose.onNodeWithText("الفاتحة").performClick()
        val save = compose.onNodeWithContentDescription("حفظ الآية ٢")
        if (compose.onAllNodes(hasContentDescription("حفظ الآية ٢")).fetchSemanticsNodes().isNotEmpty()) save.performClick()
        compose.waitUntil(30_000) {
            compose.onAllNodes(hasContentDescription("إزالة حفظ الآية ٢")).fetchSemanticsNodes().isNotEmpty()
        }
        val back = hasContentDescription("رجوع")
        if (compose.onAllNodes(back).fetchSemanticsNodes().isNotEmpty()) compose.onNode(back).performClick()
        compose.onNodeWithText("الإعدادات").performClick()
        choose("داكن")
        choose("مطابق")
        awaitSelected("مطابق")
        compose.activityRule.scenario.recreate()
        compose.waitUntil(20_000) { compose.onAllNodesWithText("داكن").fetchSemanticsNodes().isNotEmpty() }
        awaitSelected("داكن")
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("مطابق"))
        awaitSelected("مطابق")

        val resolver = context.contentResolver
        val downloads = MediaStore.Downloads.EXTERNAL_CONTENT_URI
        val file = requireNotNull(resolver.insert(downloads, ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "اختبار-إرثي.csv")
            put(MediaStore.MediaColumns.MIME_TYPE, "text/csv")
        }))
        try {
            val intent = withDocumentResult(file, "text/csv") {
                choose("تصدير المحفوظات")
            }
            assertEquals("محفوظات-إرثي.csv", intent.getStringExtra(Intent.EXTRA_TITLE))
            val contents = awaitExport(file) { it.contains("\n1,2,") }
            assertTrue(contents.startsWith("surah,ayah,created_at_utc\n"))
            assertTrue(contents.lines().filter(String::isNotEmpty).drop(1).all {
                Regex("[0-9]+,[0-9]+,[0-9T:.Z-]+").matches(it)
            })
        } finally {
            resolver.delete(file, null, null)
        }

        choose("حذف المحفوظات والتفضيلات")
        compose.onNodeWithText("حذف").performClick()
        compose.waitUntil(30_000) {
            compose.onAllNodesWithText("حُذفت المحفوظات والتفضيلات").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("حسب النظام"))
        compose.onNodeWithText("حسب النظام").assertIsSelected()
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("مطبّع"))
        compose.onNodeWithText("مطبّع").assertIsSelected()
        compose.onNodeWithText("المحفوظات").performClick()
        compose.onNodeWithText("لم تحفظ أي آية بعد. يمكنك الحفظ من المصحف.").assertIsDisplayed()

        val after = traffic(uid)
        println("ERTHI_UID_TRAFFIC before=${networkBefore.contentToString()} after=${after.contentToString()}")
        if (networkBefore.all { it >= 0 } && after.all { it >= 0 }) assertArrayEquals(networkBefore, after)
    }

    @Test fun comparisonExportsArabicTextThroughContentResolver() {
        assumeTrue(android.os.Build.VERSION.SDK_INT >= 29)
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val resolver = context.contentResolver
        val file = requireNotNull(resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "اختبار-مقارنة-إرثي.txt")
            put(MediaStore.MediaColumns.MIME_TYPE, "text/plain")
        }))
        try {
            compose.waitUntil(150_000) { compose.onAllNodesWithText("٦٢٣٦").fetchSemanticsNodes().isNotEmpty() }
            compose.onNode(hasScrollAction()).performScrollToNode(hasText("المقارنات"))
            compose.onNodeWithText("المقارنات").performClick()
            val intent = withDocumentResult(file, "text/plain") { choose("تصدير التقرير") }
            assertEquals("مقارنات-إرثي.txt", intent.getStringExtra(Intent.EXTRA_TITLE))
            val contents = awaitExport(file) { it.contains("الأولى ناقص الثانية") }
            assertTrue(contents.contains("الفاتحة · ٧ آية · ٢٩ كلمة · ١٣٩ حرف"))
            assertTrue(contents.contains("العدّ الكوفي"))
            assertTrue(contents.contains("bf4f57b968d03f4131c070b1e285da9be0e0a108a21c910e872801ca273312c8"))
            withDocumentResult(Uri.withAppendedPath(MediaStore.Downloads.EXTERNAL_CONTENT_URI, Long.MAX_VALUE.toString()),
                "text/plain") { choose("تصدير التقرير") }
            compose.waitUntil(20_000) {
                compose.onAllNodesWithText("تعذّر التصدير").fetchSemanticsNodes().isNotEmpty()
            }
        } finally {
            resolver.delete(file, null, null)
        }
    }

    @After fun resetPreferencesForOtherTests() = runBlocking {
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as ErthiApplication
        app.settings.clear()
    }

    private fun awaitSelected(label: String) {
        val selected = hasText(label) and SemanticsMatcher.expectValue(SemanticsProperties.Selected, true)
        compose.waitUntil(20_000) { compose.onAllNodes(selected).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText(label).assertIsSelected()
    }

    private fun choose(label: String) {
        compose.onNode(hasScrollAction()).performScrollToNode(hasText(label))
        compose.onNodeWithText(label).performClick()
    }

    private fun awaitExport(uri: Uri, ready: (String) -> Boolean): String {
        val resolver = InstrumentationRegistry.getInstrumentation().targetContext.contentResolver
        var text = ""
        compose.waitUntil(30_000) {
            text = try {
                resolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            } catch (_: FileNotFoundException) {
                // MediaStore may publish the row before the asynchronous writer creates the file.
                ""
            }
            ready(text)
        }
        return text
    }

    private fun withDocumentResult(uri: Uri, mime: String, action: () -> Unit): Intent {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val captured = java.util.concurrent.atomic.AtomicReference<Intent>()
        val monitor = object : Instrumentation.ActivityMonitor() {
            override fun onStartActivity(intent: Intent): Instrumentation.ActivityResult? {
                if (intent.action != Intent.ACTION_CREATE_DOCUMENT || intent.type != mime) return null
                captured.set(Intent(intent))
                return Instrumentation.ActivityResult(Activity.RESULT_OK, Intent().setData(uri))
            }
        }
        instrumentation.addMonitor(monitor)
        try {
            action()
            compose.waitUntil(20_000) { captured.get() != null }
            return requireNotNull(captured.get())
        } finally {
            instrumentation.removeMonitor(monitor)
        }
    }

    private fun traffic(uid: Int) = longArrayOf(TrafficStats.getUidRxBytes(uid), TrafficStats.getUidTxBytes(uid))
}
