package com.kishan.trackeasy.data

import com.google.firebase.firestore.FirebaseFirestore
import com.kishan.trackeasy.models.Category
import com.kishan.trackeasy.models.CategoryDefaults
import com.kishan.trackeasy.models.CategoryType
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.tasks.await

class CategoryRepository {

    private val db = FirebaseFirestore.getInstance()

    // Returns a Flow of ALL categories (system defaults + user's custom ones merged)
    // System defaults always appear first, sorted by name
    // User categories appear after, sorted by name
    fun getCategoriesFlow(uid: String, type: CategoryType): Flow<List<Category>> {
        val typeString = type.name.lowercase()
        val systemDefaults = CategoryDefaults.getDefaultsForType(type).sortedBy { it.name }
        
        val userCategoriesFlow = callbackFlow<List<Category>> {
            val collectionRef = db.collection("users").document(uid).collection("categories")
            val listenerRegistration = collectionRef
                .whereEqualTo("type", typeString)
                .addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        close(error)
                        return@addSnapshotListener
                    }
                    if (snapshot != null) {
                        val userCategories = snapshot.toObjects(Category::class.java).sortedBy { it.name }
                        trySend(userCategories)
                    } else {
                        trySend(emptyList())
                    }
                    Unit
                }

            awaitClose { listenerRegistration.remove() }
        }

        return combine(flowOf(systemDefaults), userCategoriesFlow) { defaults: List<Category>, userCats: List<Category> ->
            defaults + userCats
        }
    }

    suspend fun addCategory(uid: String, category: Category): Result<Unit> {
        return try {
            val collectionRef = db.collection("users").document(uid).collection("categories")
            val documentRef = collectionRef.document() // Auto-generate ID
            val categoryWithId = category.copy(id = documentRef.id, ownerId = uid)
            documentRef.set(categoryWithId).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateCategory(uid: String, category: Category): Result<Unit> {
        if (category.isSystem) return Result.failure(IllegalArgumentException("Cannot update a system category"))
        if (category.id.isEmpty()) return Result.failure(IllegalArgumentException("Category ID cannot be empty"))
        
        return try {
            db.collection("users")
                .document(uid)
                .collection("categories")
                .document(category.id)
                .set(category)
                .await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteCategory(uid: String, categoryId: String): Result<Unit> {
        if (categoryId.startsWith("system_")) {
            return Result.failure(IllegalArgumentException("Cannot delete system category"))
        }
        
        return try {
            db.collection("users")
                .document(uid)
                .collection("categories")
                .document(categoryId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
