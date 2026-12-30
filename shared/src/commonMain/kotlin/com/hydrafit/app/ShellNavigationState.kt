package com.hydrafit.app

import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner

/**
 * The shell navigation lifetime. A full local-data reset starts a new generation so the old
 * NavController and its saved tab stacks cannot be restored, and opens setup once on the new shell.
 */
internal data class ShellResetState(
    val generation: Int = 0,
    val openSetupOnNextShell: Boolean = false
) {
    fun afterAllDataReset(): ShellResetState = ShellResetState(
        generation = generation + 1,
        openSetupOnNextShell = true
    )

    fun setupOpened(): ShellResetState = copy(openSetupOnNextShell = false)
}

/**
 * Owns the shell's NavBackStackEntry ViewModel stores. Clearing it when the shell generation changes
 * tears down every tab-scoped ViewModel, including entries parked in saved tab state.
 */
internal class ShellViewModelStoreOwner : ViewModelStoreOwner {
    override val viewModelStore: ViewModelStore = ViewModelStore()

    fun clear() {
        viewModelStore.clear()
    }
}
