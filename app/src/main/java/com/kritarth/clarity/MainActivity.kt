package com.kritarth.clarity

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.fragment.app.FragmentActivity
import com.kritarth.clarity.ui.ClarityApp
import com.kritarth.clarity.ui.RootViewModel
import com.kritarth.clarity.ui.theme.ClarityTheme

/** Single activity. Extends FragmentActivity because BiometricPrompt requires it. */
class MainActivity : FragmentActivity() {

    private val rootViewModel: RootViewModel by viewModels { RootViewModel.factory(appGraph) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Transparent 3-button navigation bar: the floating glass bar provides its own contrast.
        window.isNavigationBarContrastEnforced = false
        // A notification or the Quick Settings tile may have started us; a restored instance already handled it.
        if (savedInstanceState == null) rootViewModel.handleIntent(intent)
        setContent {
            ClarityTheme {
                ClarityApp(rootViewModel)
            }
        }
    }

    /** MainActivity is singleTask: notifications and the tile arrive here while the app is already running. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        rootViewModel.handleIntent(intent)
    }
}
