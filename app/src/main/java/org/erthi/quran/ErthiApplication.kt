package org.erthi.quran

import android.app.Application
import androidx.room.Room
import org.erthi.quran.data.QuranDatabase
import org.erthi.quran.data.SettingsRepository

class ErthiApplication : Application() {
    val database by lazy {
        Room.databaseBuilder(this, QuranDatabase::class.java, "erthi-quran.db").build()
    }
    val settings by lazy { SettingsRepository(this) }
}
