package com.kritarth.clarity.security

import com.kritarth.clarity.domain.repository.AppLockController
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * In-memory app-lock state, never persisted. It starts locked (fail closed) so no content is composed before the
 * UI has applied the user's setting via [lockIfEnabled]; with the lock disabled that call unlocks immediately.
 */
class AppLockControllerImpl : AppLockController {

    private val state = MutableStateFlow(true)

    override val isLocked: StateFlow<Boolean> = state.asStateFlow()

    override fun lockIfEnabled(enabled: Boolean) {
        state.value = enabled
    }

    override fun markUnlocked() {
        state.value = false
    }
}
