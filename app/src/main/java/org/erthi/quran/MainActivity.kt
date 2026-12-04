package org.erthi.quran

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.runtime.CompositionLocalProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.erthi.quran.ui.ErthiApp
import org.erthi.quran.ui.ErthiTheme

class MainActivity : ComponentActivity() {
    private val model by viewModels<QuranViewModel>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { QuranApplication(model) }
    }
    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) model.recitationPlayer.pause()
    }
}

@Composable
private fun QuranApplication(model: QuranViewModel) {
    val settings by model.preferences.collectAsStateWithLifecycle()
    CompositionLocalProvider(LocalLayoutDirection provides if (settings.ltr) LayoutDirection.Ltr else LayoutDirection.Rtl) {
        ErthiTheme(settings.appearance) { ErthiApp(model, settings) }
    }
}
