package org.erthi.quran

import androidx.room.Room
import androidx.room.withTransaction
import android.os.SystemClock
import kotlinx.coroutines.CancellationException
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.erthi.quran.core.QuranIndex
import org.erthi.quran.core.VerifiedCorpus
import org.erthi.quran.core.SearchMode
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
            val indexStart = SystemClock.elapsedRealtime()
            val index = QuranIndex(VerifiedCorpus.load(asset("source.properties"), asset("surahs.tsv"), asset("verses.txt")))
            println("ERTHI_INDEX_BUILD_MS=${SystemClock.elapsedRealtime() - indexStart}")
            for (query in listOf("بسم", "الله", "بسم الله", "نص غير مطابق")) {
                repeat(3) { index.search(query, SearchMode.NORMALIZED) }
                val durations = List(12) {
                    val before = System.nanoTime()
                    index.search(query, SearchMode.NORMALIZED)
                    (System.nanoTime() - before) / 1_000.0
                }.sorted()
                println("ERTHI_QUERY_US query=$query median=${durations[6]} p95=${durations.last()}")
            }
            val bookmark = BookmarkRow(1, 7, 123)
            withDatabase(context, name) { db ->
                val started = SystemClock.elapsedRealtime()
                db.install(index)
                println("ERTHI_FIRST_ROOM_INSTALL_MS=${SystemClock.elapsedRealtime() - started}")
                db.bookmarks().insert(bookmark)
                db.bookmarks().insert(bookmark.copy(createdAt = 456))
                db.install(index)
                assertEquals(114, db.corpus().surahCount())
                assertEquals(6_236, db.corpus().verseCount())
                assertEquals(77_433, db.corpus().tokenCount())
                assertEquals(index.corpus.source.sha256, db.corpus().source()?.sha256)
                assertEquals(index.corpus.ayahs.map { it.sourceText }, db.corpus().versesInOrder().map { it.original })
                assertEquals(index.corpus.ayahs.map { index.indexedText(it.ref) }, db.corpus().versesInOrder().map { it.indexed })
                val interrupted = runCatching {
                    db.withTransaction {
                        db.corpus().clearAyahs()
                        throw CancellationException("test interruption")
                    }
                }
                assertEquals(true, interrupted.exceptionOrNull() is CancellationException)
                assertEquals(6_236, db.corpus().verseCount())
                assertEquals(77_433, db.corpus().tokenCount())
            }
            withDatabase(context, name) { db ->
                val opening = SystemClock.elapsedRealtime()
                assertEquals(6_236, db.corpus().verseCount())
                println("ERTHI_ROOM_REOPEN_AND_QUERY_MS=${SystemClock.elapsedRealtime() - opening}")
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
