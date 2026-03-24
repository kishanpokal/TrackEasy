package com.kishan.trackeasy.models

import com.google.firebase.firestore.PropertyName

enum class CategoryType {
    EXPENSE,
    INCOME,
    GOAL,
    BUDGET
}

data class Category(
    val id: String = "",
    val name: String = "",
    val color: String = "",
    val type: String = "",
    @get:PropertyName("isSystem") @set:PropertyName("isSystem")
    var isSystem: Boolean = false,
    val ownerId: String = ""
)
