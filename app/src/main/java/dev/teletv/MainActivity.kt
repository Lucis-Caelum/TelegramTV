package dev.teletv

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import android.view.WindowManager
import androidx.tv.material3.MaterialTheme

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        // Android TV keyboards are floating overlays. Keep the 3-pane layout stable
        // instead of resizing the activity and leaving a large empty area above the IME.
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING)
        setContent {
            val theme by vm.theme.collectAsState()
            MaterialTheme {
                DesktopApp(vm, paletteFor(theme))
            }
        }
    }
}
