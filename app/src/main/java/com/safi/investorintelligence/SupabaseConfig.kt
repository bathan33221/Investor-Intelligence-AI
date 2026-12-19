package com.safi.investorintelligence

import android.content.Context

data class SupabaseSettings(
    val projectUrl: String,
    val publishableKey: String
) {
    val isValid: Boolean
        get() = projectUrl.startsWith("https://") &&
            projectUrl.endsWith(".supabase.co") &&
            publishableKey.isNotBlank()
}

class SupabaseConfig(context: Context) {
    private val prefs = context.getSharedPreferences("investor_intelligence_config", Context.MODE_PRIVATE)

    fun read(): SupabaseSettings = SupabaseSettings(
        projectUrl = prefs.getString("project_url", "").orEmpty().trimEnd('/'),
        publishableKey = prefs.getString("publishable_key", "").orEmpty()
    )

    fun save(projectUrl: String, publishableKey: String) {
        prefs.edit()
            .putString("project_url", projectUrl.trim().trimEnd('/'))
            .putString("publishable_key", publishableKey.trim())
            .apply()
    }

    fun clear() {
        prefs.edit().clear().apply()
    }
}
