package com.kishan.trackeasy.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.kishan.trackeasy.data.RecurringRepository

/**
 * Factory for [RecurringViewModel].
 * Follows the same pattern as [CategoryViewModelFactory].
 */
class RecurringViewModelFactory(
    private val repo: RecurringRepository,
    private val uid: String
) : ViewModelProvider.Factory {

    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(RecurringViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return RecurringViewModel(repo, uid) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
