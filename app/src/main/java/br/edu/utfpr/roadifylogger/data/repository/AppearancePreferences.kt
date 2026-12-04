package br.edu.utfpr.roadifylogger.data.repository

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

class AppearancePreferences(context: Context) {
    private val preferences = context.getSharedPreferences("app_appearance", Context.MODE_PRIVATE)
    private val selectedTheme = MutableStateFlow(preferences.getString("theme", "system") ?: "system")
    val theme = selectedTheme.asStateFlow()

    fun setTheme(value: String) {
        require(value in setOf("system", "light", "dark", "oled"))
        preferences.edit().putString("theme", value).apply()
        selectedTheme.value = value
    }
}
