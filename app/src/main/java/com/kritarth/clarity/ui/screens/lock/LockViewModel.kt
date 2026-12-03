package com.kritarth.clarity.ui.screens.lock

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.kritarth.clarity.domain.repository.AppGraph
import com.kritarth.clarity.domain.repository.AppLockController

/** Thin bridge from the biometric layer to the in-memory lock state. */
class LockViewModel(private val appLock: AppLockController) : ViewModel() {

    /** Called after a successful BiometricPrompt result; flips the lock state so content may compose. */
    fun onAuthenticated() {
        appLock.markUnlocked()
    }

    companion object {
        fun factory(graph: AppGraph): ViewModelProvider.Factory = viewModelFactory {
            initializer { LockViewModel(graph.appLock) }
        }
    }
}
