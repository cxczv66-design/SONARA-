package com.example

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import com.example.data.SonaraCore
import com.example.player.SonaraPlaybackService
import com.example.ui.navigation.SonaraApp
import com.example.updater.AppUpdateManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private var openNowPlayingTrigger by mutableIntStateOf(0)
    private var openUpdateDialogTrigger by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleLaunchIntent(intent)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        setContent {
            SonaraApp(
                openNowPlayingTrigger = openNowPlayingTrigger,
                openUpdateDialogTrigger = openUpdateDialogTrigger
            )
        }
        window.decorView.post {
            lifecycleScope.launch(Dispatchers.IO) {
                SonaraCore.getInstance(applicationContext).appUpdateManager.checkOnStartupIfNeeded()
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleLaunchIntent(intent)
    }

    private fun handleLaunchIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(SonaraPlaybackService.EXTRA_OPEN_NOW_PLAYING, false) == true) {
            openNowPlayingTrigger += 1
            intent.removeExtra(SonaraPlaybackService.EXTRA_OPEN_NOW_PLAYING)
        }
        if (intent?.getBooleanExtra(AppUpdateManager.EXTRA_OPEN_UPDATE_DIALOG, false) == true) {
            openUpdateDialogTrigger += 1
            intent.removeExtra(AppUpdateManager.EXTRA_OPEN_UPDATE_DIALOG)
        }
    }
}

// SONARA v1.0.2 update test
