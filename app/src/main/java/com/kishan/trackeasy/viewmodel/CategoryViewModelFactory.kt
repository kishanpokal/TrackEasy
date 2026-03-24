package com.kishan.trackeasy.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.kishan.trackeasy.data.CategoryRepository

class CategoryViewModelFactory(
    private val repo: CategoryRepository,
    private val uid: String,
    private val userType: String
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(CategoryViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return CategoryViewModel(repo, uid, userType) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
