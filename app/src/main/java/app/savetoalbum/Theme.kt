package app.savetoalbum

import android.content.Context
import android.content.res.Configuration
import android.view.ContextThemeWrapper

/** SYSTEM follows the phone's own light or night setting. */
enum class ThemeMode(val label: Int, val icon: Int) {
    SYSTEM(R.string.mode_system, R.drawable.ic_system),
    LIGHT(R.string.mode_light, R.drawable.ic_sun),
    NIGHT(R.string.mode_night, R.drawable.ic_moon),
}

// Stored as "night" = true or false. No value means SYSTEM.
fun Context.themeMode(): ThemeMode {
    val saved = settings()
    return when {
        !saved.contains("night") -> ThemeMode.SYSTEM
        saved.getBoolean("night", false) -> ThemeMode.NIGHT
        else -> ThemeMode.LIGHT
    }
}

fun Context.saveThemeMode(mode: ThemeMode) = settings().edit().apply {
    if (mode == ThemeMode.SYSTEM) remove("night") else putBoolean("night", mode == ThemeMode.NIGHT)
}.apply()

/** Call from attachBaseContext. */
fun ContextThemeWrapper.applySavedTheme(base: Context) {
    val mode = base.themeMode()
    if (mode == ThemeMode.SYSTEM) return
    applyOverrideConfiguration(Configuration().apply {
        fontScale = 0f // Zero means unset, which keeps the phone's text size.
        uiMode = if (mode == ThemeMode.NIGHT) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
    })
}
