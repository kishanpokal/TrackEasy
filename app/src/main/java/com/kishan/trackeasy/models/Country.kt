package com.kishan.trackeasy.models

data class Country(
    val country: String,
    val code: String,
    val currency: String,
    val phoneLength: Int
) {
    val name: String get() = country // helper for dropdown
}
