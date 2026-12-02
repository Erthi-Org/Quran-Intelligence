package org.erthi.quran.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import org.erthi.quran.core.ArabicText
import org.erthi.quran.core.QuranIndex

@Entity
data class CorpusSourceRow(
    @androidx.room.PrimaryKey val id: String,
    val provider: String,
    val publisher: String,
    val edition: String,
    val riwayah: String,
    val numbering: String,
    val basmala: String,
    val license: String,
    val licenseUrl: String,
    val sourceUrl: String,
    val sha256: String,
    val surahsSha256: String,
    val importedOn: String,
    val verseCount: Int,
    val indexRule: String,
)

@Entity
data class SurahRow(@androidx.room.PrimaryKey val id: Int, val arabicName: String, val verseCount: Int)

@Entity(
    primaryKeys = ["surahId", "number"],
    foreignKeys = [
        ForeignKey(entity = SurahRow::class, parentColumns = ["id"], childColumns = ["surahId"]),
        ForeignKey(entity = CorpusSourceRow::class, parentColumns = ["id"], childColumns = ["sourceId"]),
    ],
    indices = [Index("sourceId")],
)
data class AyahRow(
    val surahId: Int,
    val number: Int,
    val original: String,
    val indexed: String,
    val sourceId: String,
)

@Entity(
    primaryKeys = ["surahId", "ayahNumber", "position"],
    foreignKeys = [ForeignKey(
        entity = AyahRow::class, parentColumns = ["surahId", "number"],
        childColumns = ["surahId", "ayahNumber"], onDelete = ForeignKey.CASCADE,
    )],
)
data class TokenRow(
    val surahId: Int,
    val ayahNumber: Int,
    val position: Int,
    val original: String,
    val normalized: String,
    val rule: String,
)

@Entity(primaryKeys = ["surahId", "ayahNumber"])
data class BookmarkRow(val surahId: Int, val ayahNumber: Int, val createdAt: Long)

@Dao
interface CorpusDao {
    @Query("SELECT * FROM CorpusSourceRow LIMIT 1") suspend fun source(): CorpusSourceRow?
    @Query("SELECT * FROM AyahRow ORDER BY surahId, number") suspend fun versesInOrder(): List<AyahRow>
    @Query("SELECT count(*) FROM AyahRow") suspend fun verseCount(): Int
    @Query("SELECT count(*) FROM SurahRow") suspend fun surahCount(): Int
    @Query("SELECT count(*) FROM TokenRow") suspend fun tokenCount(): Int
    @Insert suspend fun insertSource(source: CorpusSourceRow)
    @Insert suspend fun insertSurahs(surahs: List<SurahRow>)
    @Insert suspend fun insertAyahs(ayahs: List<AyahRow>)
    @Insert suspend fun insertTokens(tokens: List<TokenRow>)
    @Query("DELETE FROM AyahRow") suspend fun clearAyahs()
    @Query("DELETE FROM SurahRow") suspend fun clearSurahs()
    @Query("DELETE FROM CorpusSourceRow") suspend fun clearSources()
}

@Dao
abstract class BookmarkDao {
    @Query("SELECT * FROM BookmarkRow ORDER BY createdAt DESC, surahId, ayahNumber")
    abstract fun observe(): Flow<List<BookmarkRow>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun insert(bookmark: BookmarkRow): Long

    @Query("DELETE FROM BookmarkRow WHERE surahId = :surah AND ayahNumber = :ayah")
    abstract suspend fun remove(surah: Int, ayah: Int)

    @Query("DELETE FROM BookmarkRow") abstract suspend fun clear()
}

@Database(
    entities = [CorpusSourceRow::class, SurahRow::class, AyahRow::class, TokenRow::class, BookmarkRow::class],
    version = 1,
    exportSchema = true,
)
abstract class QuranDatabase : RoomDatabase() {
    abstract fun corpus(): CorpusDao
    abstract fun bookmarks(): BookmarkDao
}

suspend fun QuranDatabase.install(index: QuranIndex) = withTransaction {
    val source = index.corpus.source
    val row = CorpusSourceRow(
        source.datasetVersion, source.provider, source.publisher, source.edition, source.riwayah,
        source.numbering, source.basmala, source.license, source.licenseUrl, source.sourceUrl,
        source.sha256, source.surahsSha256, source.importedOn.toString(), source.verseCount,
        ArabicText.NORMALIZATION_RULE + "/" + ArabicText.TOKEN_RULE,
    )
    val dao = corpus()
    if (dao.source() == row && dao.verseCount() == index.counts.verses &&
        dao.surahCount() == index.counts.surahs && dao.tokenCount() == index.counts.words
    ) return@withTransaction

    dao.clearAyahs()
    dao.clearSurahs()
    dao.clearSources()
    dao.insertSource(row)
    dao.insertSurahs(index.corpus.surahs.map { SurahRow(it.id, it.name, it.verseCount) })
    index.corpus.surahs.forEach { surah ->
        val ayahs = index.ayahs(surah.id)
        dao.insertAyahs(ayahs.map {
            AyahRow(surah.id, it.ref.verse, it.sourceText, index.indexedText(it.ref), row.id)
        })
        dao.insertTokens(ayahs.flatMap { ayah ->
            index.tokens(ayah.ref).map {
                TokenRow(surah.id, ayah.ref.verse, it.position, it.text, it.normalized, ArabicText.TOKEN_RULE)
            }
        })
    }
}
