package com.kishan.trackeasy.utils

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.kishan.trackeasy.models.Country

fun loadCountriesFromAssets(context: Context): List<Country> {
    return try {
        val json = context.assets.open("countries.json").bufferedReader().use { it.readText() }
        val type = object : TypeToken<List<Country>>() {}.type
        Gson().fromJson(json, type)
    } catch (e: Exception) {
        android.util.Log.e("CountryUtils", "Error loading countries from assets", e)
        emptyList()
    }
}
