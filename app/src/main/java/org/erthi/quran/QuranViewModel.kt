package org.erthi.quran

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.erthi.quran.core.AyahRef
import org.erthi.quran.core.QuranIndex
import org.erthi.quran.core.SearchMode
import org.erthi.quran.core.VerifiedCorpus
import org.erthi.quran.data.Appearance
import org.erthi.quran.data.BookmarkRow
import org.erthi.quran.data.UserSettings
import org.erthi.quran.data.install

sealed interface CorpusState {
    data object Loading : CorpusState
    data class Ready(val index: QuranIndex) : CorpusState
    data object Unavailable : CorpusState
}

class QuranViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as ErthiApplication
    private val database = app.database
    private val settings = app.settings
    private val mutableCorpus = MutableStateFlow<CorpusState>(CorpusState.Loading)
    val corpus = mutableCorpus.asStateFlow()
    private val mutableMessage = MutableStateFlow<String?>(null)
    val message = mutableMessage.asStateFlow()
    val preferences = settings.values.stateIn(viewModelScope, SharingStarted.Eagerly, UserSettings())
    val bookmarks = database.bookmarks().observe()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init { loadCorpus() }

    fun loadCorpus() = viewModelScope.launch {
        mutableCorpus.value = CorpusState.Loading
        mutableCorpus.value = try {
            val index = withContext(Dispatchers.IO) {
                fun asset(name: String) = app.assets.open("corpus/$name").use { it.readBytes() }
                val verified = VerifiedCorpus.load(asset("source.properties"), asset("surahs.tsv"), asset("verses.txt"))
                QuranIndex(verified).also { database.install(it) }
            }
            CorpusState.Ready(index)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            android.util.Log.e("QuranCorpus", "Local corpus failed verification or installation", error)
            CorpusState.Unavailable
        }
    }

    fun bookmark(ref: AyahRef, saved: Boolean) = update {
        if (saved) database.bookmarks().insert(BookmarkRow(ref.surah, ref.verse, System.currentTimeMillis()))
        else database.bookmarks().remove(ref.surah, ref.verse)
    }

    fun changeScale(value: Float) = update { settings.setScale(value) }
    fun changeAppearance(value: Appearance) = update { settings.setAppearance(value) }
    fun changeSearchMode(value: SearchMode) = update { settings.setMode(value) }
    fun clearPersonalData() = update {
        database.bookmarks().clear()
        settings.clear()
        mutableMessage.value = "حُذفت المحفوظات والتفضيلات"
    }

    fun clearMessage() { mutableMessage.value = null }

    private fun update(action: suspend () -> Unit) = viewModelScope.launch {
        try {
            action()
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            mutableMessage.value = "تعذّر حفظ التغيير. حاول مجددًا."
        }
    }
}
