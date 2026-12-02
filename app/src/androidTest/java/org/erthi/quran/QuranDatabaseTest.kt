package org.erthi.quran

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.erthi.quran.core.QuranIndex
import org.erthi.quran.core.VerifiedCorpus
import org.erthi.quran.data.BookmarkRow
import org.erthi.quran.data.QuranDatabase
import org.erthi.quran.data.install
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class QuranDatabaseTest {
    @Test fun verifiedInstallIsIdempotentAndPreservesBookmarksOnReopen() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "quran-acceptance-test.db"
        context.deleteDatabase(name)
        try {
            fun asset(file: String) = context.assets.open("corpus/$file").use { it.readBytes() }
            val index = QuranIndex(VerifiedCorpus.load(asset("source.properties"), asset("surahs.tsv"), asset("verses.txt")))
            val bookmark = BookmarkRow(1, 7, 123)
            withDatabase(context, name) { db ->
                db.install(index)
                db.bookmarks().insert(bookmark)
                db.bookmarks().insert(bookmark.copy(createdAt = 456))
                db.install(index)
                assertEquals(114, db.corpus().surahCount())
                assertEquals(6_236, db.corpus().verseCount())
                assertEquals(77_433, db.corpus().tokenCount())
                assertEquals(index.corpus.source.sha256, db.corpus().source()?.sha256)
            }
            withDatabase(context, name) { db ->
                assertEquals(listOf(bookmark), db.bookmarks().observe().first())
                db.bookmarks().clear()
                assertEquals(emptyList<BookmarkRow>(), db.bookmarks().observe().first())
                assertEquals(6_236, db.corpus().verseCount())
            }
        } finally {
            context.deleteDatabase(name)
        }
        Unit
    }

    private suspend fun withDatabase(
        context: android.content.Context, name: String, action: suspend (QuranDatabase) -> Unit,
    ) {
        val database = Room.databaseBuilder(context, QuranDatabase::class.java, name).build()
        try {
            action(database)
        } finally {
            database.close()
        }
    }
}
