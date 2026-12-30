package com.hydrafit.app

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ShellNavigationStateTest {

    @Test
    fun fullResetAdvancesTheShellGenerationAndOpensSetupOnce() {
        val initial = ShellResetState()
        val reset = initial.afterAllDataReset()

        assertEquals(1, reset.generation)
        assertTrue(reset.openSetupOnNextShell)

        val opened = reset.setupOpened()
        assertEquals(1, opened.generation)
        assertFalse(opened.openSetupOnNextShell)

        val second = opened.afterAllDataReset()
        assertEquals(2, second.generation)
        assertTrue(second.openSetupOnNextShell)
        assertEquals(ShellResetState(generation = 1), opened)
    }

    @Test
    fun clearingTheShellStoreClearsTabScopedViewModels() {
        val owner = ShellViewModelStoreOwner()
        val viewModel = ViewModelProvider(owner)[TrackedShellViewModel::class.java]

        owner.clear()

        assertTrue(viewModel.cleared)
    }

    class TrackedShellViewModel : ViewModel() {
        var cleared = false
            private set

        override fun onCleared() {
            cleared = true
        }
    }
}
