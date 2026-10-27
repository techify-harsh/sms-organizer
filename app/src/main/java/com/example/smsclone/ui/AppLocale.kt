package com.example.smsclone.ui

import android.app.Activity
import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import java.util.Locale

/**
 * S01 app language. Android 13+ has per-app languages (LocaleManager, listed in res/xml/locales_config.xml, and the
 * system's own per-app language screen shows the same choice). Below 13 the tag is kept in plain shared preferences,
 * read before the activity's resources exist, and applied by wrapping its base context.
 */
object AppLocale {
    /** "" follows the phone. */
    val TAGS = listOf("", "en", "hi", "gu", "mr", "ta", "te")
    private const val PREFS = "app_locale"
    private const val KEY = "tag"

    /** Each language in its own script, so someone who cannot read the current one can still find theirs. */
    fun nativeName(tag: String): String = when (tag) {
        "en" -> "English"; "hi" -> "हिन्दी"; "gu" -> "ગુજરાતી"; "mr" -> "मराठी"; "ta" -> "தமிழ்"; "te" -> "తెలుగు"; else -> tag
    }

    fun current(context: Context): String =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.getSystemService(LocaleManager::class.java).applicationLocales.get(0)?.language.orEmpty()
        } else {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "").orEmpty()
        }

    fun set(activity: Activity, tag: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            // The system recreates the activity with the new configuration.
            activity.getSystemService(LocaleManager::class.java).applicationLocales =
                if (tag.isEmpty()) LocaleList.getEmptyLocaleList() else LocaleList.forLanguageTags(tag)
        } else {
            activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, tag).apply()
            activity.recreate()
        }
    }

    /** Below Android 13 only: the activity's base context in the chosen language. */
    fun wrap(base: Context): Context {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) return base
        val tag = base.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "").orEmpty()
        if (tag.isEmpty()) return base
        val config = Configuration(base.resources.configuration).apply { setLocale(Locale.forLanguageTag(tag)) }
        return base.createConfigurationContext(config)
    }
}
