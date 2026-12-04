package org.erthi.quran

import android.app.Application
import androidx.room.Room
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.erthi.quran.audio.RecitationLibrary
import org.erthi.quran.audio.RecitationStorage
import org.erthi.quran.data.QuranDatabase
import org.erthi.quran.data.SettingsRepository

class ErthiApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        recitationLibrary.restoreQueuedWork()
    }

    val database by lazy {
        Room.databaseBuilder(this, QuranDatabase::class.java, "erthi-quran.db").build()
    }
    internal val recitationStorage by lazy {
        RecitationStorage(this, CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate))
    }
    internal val recitationLibrary by lazy { RecitationLibrary(this, recitationStorage) }
    val settings by lazy { SettingsRepository(this) }
}
