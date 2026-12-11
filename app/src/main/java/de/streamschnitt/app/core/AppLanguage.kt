package de.streamschnitt.app.core

import android.content.Context
import android.content.res.Configuration
import de.streamschnitt.app.BuildConfig
import java.util.Locale

/** UI language chosen in the app (independent of the system language). */
object AppLanguage {
    data class Language(val tag: String, val nativeName: String, val rtl: Boolean = false)

    /** German first, then the ten additional languages in the order of the specification. */
    val all = listOf(
        Language("de", "Deutsch"),
        Language("en", "English"),
        Language("zh", "中文（普通话）"),
        Language("hi", "हिन्दी"),
        Language("es", "Español"),
        Language("fr", "Français"),
        Language("ar", "العربية", rtl = true),
        Language("bn", "বাংলা"),
        Language("pt", "Português"),
        Language("ru", "Русский"),
        Language("ur", "اردو", rtl = true),
    )

    private const val PREFS = "ui"
    private const val KEY_LANGUAGE = "language"
    private const val KEY_CHOSEN = "languageChosen"

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun current(context: Context): String {
        val tag = prefs(context).getString(KEY_LANGUAGE, null) ?: BuildConfig.DEFAULT_LANGUAGE
        return if (all.any { it.tag == tag }) tag else BuildConfig.DEFAULT_LANGUAGE
    }

    fun language(tag: String): Language = all.firstOrNull { it.tag == tag } ?: all.first()
    fun isRtl(tag: String) = language(tag).rtl

    fun set(context: Context, tag: String) {
        prefs(context).edit().putString(KEY_LANGUAGE, tag).apply()
    }

    /** GitHub edition: the language screen is shown once after installation. */
    fun needsFirstStartPicker(context: Context): Boolean =
        BuildConfig.FIRST_START_LANGUAGE_PICKER && !prefs(context).getBoolean(KEY_CHOSEN, false)

    fun markChosen(context: Context) {
        prefs(context).edit().putBoolean(KEY_CHOSEN, true).apply()
    }

    fun wrap(base: Context): Context {
        val locale = Locale.forLanguageTag(current(base))
        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        config.setLayoutDirection(locale)
        return base.createConfigurationContext(config)
    }
}
