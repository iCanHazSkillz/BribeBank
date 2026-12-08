package com.homeflixlab.bribebank

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.homeflixlab.bribebank.core.designsystem.theme.BribeBankTheme
import com.homeflixlab.bribebank.ui.BribeBankApp
import com.homeflixlab.bribebank.ui.MainUiState
import com.homeflixlab.bribebank.ui.MainViewModel
import com.homeflixlab.bribebank.core.data.invite.InviteRepository
import com.homeflixlab.bribebank.core.push.PushNavigation
import com.homeflixlab.bribebank.core.update.AppUpdatePrompt
import com.homeflixlab.bribebank.core.update.AppUpdates
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    @Inject lateinit var invites: InviteRepository
    @Inject lateinit var pushNavigation: PushNavigation

    // Registered here: the result launcher must exist before the activity starts.
    private val updates = AppUpdates(this)

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        // Keep the splash up until settings and the saved session are loaded (no network wait).
        splash.setKeepOnScreenCondition { viewModel.uiState.value is MainUiState.Loading }
        // A join link (only on a fresh start: a recreated activity already handled it).
        if (savedInstanceState == null) openLink(intent)

        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val ready = uiState as? MainUiState.Ready ?: return@setContent
            val theme = ready.theme
            DisposableEffect(theme.isDark) {
                val style = if (theme.isDark) {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                onDispose {}
            }
            BribeBankTheme(theme = theme) {
                BribeBankApp(flow = ready.flow, invites = invites)
                AppUpdatePrompt(updates)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openLink(intent)
    }

    /** A notification tap or shortcut (bribebank://open…), or a join link. */
    private fun openLink(intent: Intent?) {
        val uri = intent?.data?.toString()
        if (!pushNavigation.offer(uri)) invites.offer(uri)
    }
}
