package com.focuslock.app.lockdown

import android.content.Context
import android.content.res.Configuration
import android.os.LocaleList
import java.util.Locale

/**
 * Applies the in-app language choice (Settings → Language) to a context.
 * "system" (the default) means: follow the phone language, change nothing.
 */
object LocaleHelper {

    // Keep in sync with Store's preferences file/keys.
    private const val PREFS = "focuslock_state"
    private const val KEY_UI_LANGUAGE = "ui_language"

    fun wrap(base: Context): Context {
        val code = try {
            base.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(KEY_UI_LANGUAGE, "hinglish")
        } catch (_: Exception) {
            null
        }
        if (code == "system") return base
        val locale = if (code.isNullOrEmpty() || code == "hinglish") {
            Locale.forLanguageTag("hi-Latn-IN")
        } else {
            Locale.forLanguageTag(code)
        }
        val config = Configuration(base.resources.configuration)
        config.setLocales(LocaleList(locale))
        return base.createConfigurationContext(config)
    }
}
