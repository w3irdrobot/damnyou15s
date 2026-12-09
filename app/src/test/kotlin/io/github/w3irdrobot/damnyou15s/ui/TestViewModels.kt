package io.github.w3irdrobot.damnyou15s.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.runBlocking

/**
 * Keeps the view models a test creates so [clear] can end them the way
 * leaving their screen does.
 *
 * Clear them before closing the database and before `Dispatchers.resetMain()`.
 * A view model's coroutines run on `Dispatchers.Main`, but Room and the tests'
 * own collectors resume them from other threads. kotlinx-coroutines-test throws
 * when one of them touches `Dispatchers.Main` while it is being reset.
 */
class TestViewModels {
    private val store = ViewModelStore()
    private val viewModels = mutableListOf<ViewModel>()

    /** Returns [viewModel], kept in a [ViewModelStore] until [clear]. */
    fun <T : ViewModel> add(viewModel: T): T {
        val factory =
            object : ViewModelProvider.Factory {
                override fun <V : ViewModel> create(modelClass: Class<V>): V = modelClass.cast(viewModel)!!
            }
        val key = "view-model-${viewModels.size}"
        ViewModelProvider(store, factory)[key, viewModel.javaClass]
        viewModels += viewModel
        return viewModel
    }

    /** Clears every view model added so far and waits for its coroutines to finish. */
    fun clear() {
        val scopes = viewModels.map { it.viewModelScope.coroutineContext.job }
        store.clear()
        viewModels.clear()
        // Clearing only cancels; a coroutine another thread is resuming can
        // still be running, and it is the one that would touch Dispatchers.Main.
        runBlocking { scopes.joinAll() }
    }
}
