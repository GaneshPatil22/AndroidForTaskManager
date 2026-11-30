package com.corelearnly.brain

/** Values that come from the git-ignored secrets.properties at build time. */
data class AppConfig(
    val apiBaseUrl: String,
    val supabaseUrl: String,
    val supabasePublishableKey: String,
) {
    /** Names of the settings that are still empty, so the app can say what is missing. */
    fun missing(): List<String> = buildList {
        if (apiBaseUrl.isBlank()) add("BRAIN_API_BASE_URL")
        if (supabaseUrl.isBlank()) add("SUPABASE_URL")
        if (supabasePublishableKey.isBlank()) add("SUPABASE_PUBLISHABLE_KEY")
    }

    companion object {
        fun fromBuild() = AppConfig(
            apiBaseUrl = BuildConfig.BRAIN_API_BASE_URL,
            supabaseUrl = BuildConfig.SUPABASE_URL,
            supabasePublishableKey = BuildConfig.SUPABASE_PUBLISHABLE_KEY,
        )
    }
}
