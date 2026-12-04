package org.erthi.quran

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.erthi.quran.audio.RecitationPlayer
import org.erthi.quran.audio.openBundledRecording
import org.erthi.quran.core.AyahRef
import org.erthi.quran.core.Morphology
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
    internal val recitationStorage = app.recitationStorage
    internal val recitationLibrary get() = app.recitationLibrary
    internal val recitationPlayer = RecitationPlayer(app, { openBundledRecording(app, it) }, recitationStorage::localFile)
    internal val morphology by lazy {
        viewModelScope.async(Dispatchers.IO) {
            // AGP expands the compressed asset while merging Android assets.
            runCatching { app.assets.open("study/qac-morphology-0.4.txt").bufferedReader().useLines(Morphology::read) }
        }
    }
    private val mutableCorpus = MutableStateFlow<CorpusState>(CorpusState.Loading)
    val corpus = mutableCorpus.asStateFlow()
    private val mutableMessage = MutableStateFlow<String?>(null)
    val message = mutableMessage.asStateFlow()
    val preferences = settings.values.stateIn(viewModelScope, SharingStarted.Eagerly, UserSettings())
    @OptIn(ExperimentalCoroutinesApi::class)
    val bookmarks = corpus.map { it !is CorpusState.Loading }.distinctUntilChanged()
        .flatMapLatest { databaseReady ->
            if (databaseReady) database.bookmarks().observe() else flowOf(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private var corpusLoad: Job? = null

    init { loadCorpus() }

    fun loadCorpus() {
        if (corpusLoad?.isActive == true) return
        mutableCorpus.value = CorpusState.Loading
        corpusLoad = viewModelScope.launch {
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
    }

    fun bookmark(ref: AyahRef, saved: Boolean) = update {
        if (saved) database.bookmarks().insert(BookmarkRow(ref.surah, ref.verse, System.currentTimeMillis()))
        else database.bookmarks().remove(ref.surah, ref.verse)
    }

    fun changeScale(value: Float) = update { settings.setScale(value) }
    fun changeDirection(ltr: Boolean) = update { settings.setLtr(ltr) }

    fun changeAppearance(value: Appearance) = update { settings.setAppearance(value) }
    fun changeSearchMode(value: SearchMode) = update { settings.setMode(value) }
    internal fun preferRecording(id: String) = update { settings.setRecording(id) }

    override fun onCleared() {
        recitationPlayer.close()
        super.onCleared()
    }

    fun clearPersonalData() = update {
        corpusLoad?.join()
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
