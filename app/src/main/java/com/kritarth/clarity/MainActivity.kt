package com.kritarth.clarity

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
        setContent {
            ClarityTheme {
                ClarityApp(rootViewModel)
            }
        }
    }
}
