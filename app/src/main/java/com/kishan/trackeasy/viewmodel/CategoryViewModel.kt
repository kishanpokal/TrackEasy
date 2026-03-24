package com.kishan.trackeasy.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kishan.trackeasy.data.CategoryRepository
import com.kishan.trackeasy.models.Category
import com.kishan.trackeasy.models.CategoryType
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CategoryUiState(
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val successMessage: String? = null
)

class CategoryViewModel(
    private val repo: CategoryRepository,
    private val uid: String,
    private val userType: String
) : ViewModel() {

    val expenseCategories: StateFlow<List<Category>> = repo.getCategoriesFlow(uid, CategoryType.EXPENSE)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val incomeCategories: StateFlow<List<Category>> = repo.getCategoriesFlow(uid, CategoryType.INCOME)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val goalCategories: StateFlow<List<Category>> = repo.getCategoriesFlow(uid, CategoryType.GOAL)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val budgetCategories: StateFlow<List<Category>> = repo.getCategoriesFlow(uid, CategoryType.BUDGET)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _uiState = MutableStateFlow(CategoryUiState())
    val uiState: StateFlow<CategoryUiState> = _uiState.asStateFlow()

    fun addCategory(name: String, color: String, type: CategoryType) {
        if (!userType.equals("pro", ignoreCase = true)) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null, successMessage = null) }
            val newCategory = Category(
                name = name,
                color = color,
                type = type.name.lowercase(),
                isSystem = false,
                ownerId = uid
            )
            val result = repo.addCategory(uid, newCategory)
            if (result.isSuccess) {
                _uiState.update { it.copy(isLoading = false, successMessage = "Category added", errorMessage = null) }
                clearMessagesDelayed()
            } else {
                _uiState.update { it.copy(isLoading = false, errorMessage = result.exceptionOrNull()?.message ?: "Failed to add category", successMessage = null) }
                clearMessagesDelayed()
            }
        }
    }

    fun updateCategory(category: Category, newName: String, newColor: String) {
        if (!userType.equals("pro", ignoreCase = true)) return
        if (category.isSystem) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null, successMessage = null) }
            val updatedCategory = category.copy(name = newName, color = newColor)
            val result = repo.updateCategory(uid, updatedCategory)
            if (result.isSuccess) {
                _uiState.update { it.copy(isLoading = false, successMessage = "Category updated", errorMessage = null) }
                clearMessagesDelayed()
            } else {
                _uiState.update { it.copy(isLoading = false, errorMessage = result.exceptionOrNull()?.message ?: "Failed to update category", successMessage = null) }
                clearMessagesDelayed()
            }
        }
    }

    fun deleteCategory(category: Category) {
        if (!userType.equals("pro", ignoreCase = true)) return
        if (category.isSystem) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null, successMessage = null) }
            val result = repo.deleteCategory(uid, category.id)
            if (result.isSuccess) {
                _uiState.update { it.copy(isLoading = false, successMessage = "Category deleted", errorMessage = null) }
                clearMessagesDelayed()
            } else {
                _uiState.update { it.copy(isLoading = false, errorMessage = result.exceptionOrNull()?.message ?: "Failed to delete category", successMessage = null) }
                clearMessagesDelayed()
            }
        }
    }

    private fun clearMessagesDelayed() {
        viewModelScope.launch {
            delay(3000)
            _uiState.update { it.copy(errorMessage = null, successMessage = null) }
        }
    }
}
