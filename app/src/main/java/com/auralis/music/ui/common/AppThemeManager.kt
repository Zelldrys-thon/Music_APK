package com.auralis.music.ui.common

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.View
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class AppColorTheme(
    val id: String,
    val name: String,
    val baseColor: Int,
    val blob1: Int,
    val blob2: Int,
    val blob3: Int,
    val isVipOnly: Boolean = true
)

class AppThemeManager(context: Context) {
    private val prefs = context.getSharedPreferences("zellora_theme_prefs", Context.MODE_PRIVATE)
    private val _selectedThemeId = MutableStateFlow(prefs.getString(KEY_THEME_ID, "default") ?: "default")
    val selectedThemeId: StateFlow<String> = _selectedThemeId.asStateFlow()

    val themes: List<AppColorTheme> = listOf(
        AppColorTheme(
            id = "default",
            name = "Zellora Default",
            baseColor = Color.parseColor("#080714"),
            blob1 = Color.parseColor("#703A249E"),
            blob2 = Color.parseColor("#666E2E52"),
            blob3 = Color.parseColor("#60183D6E"),
            isVipOnly = false
        ),
        AppColorTheme(
            id = "crimson",
            name = "Merah Konser",
            baseColor = Color.parseColor("#14050B"),
            blob1 = Color.parseColor("#7A991B3A"),
            blob2 = Color.parseColor("#66B91C1C"),
            blob3 = Color.parseColor("#604C0D21")
        ),
        AppColorTheme(
            id = "neon_blue",
            name = "Biru Neon",
            baseColor = Color.parseColor("#050C1C"),
            blob1 = Color.parseColor("#7A1D4ED8"),
            blob2 = Color.parseColor("#660284C7"),
            blob3 = Color.parseColor("#601E3A8A")
        ),
        AppColorTheme(
            id = "emerald",
            name = "Hijau Zamrud",
            baseColor = Color.parseColor("#04140E"),
            blob1 = Color.parseColor("#7A059669"),
            blob2 = Color.parseColor("#660D9488"),
            blob3 = Color.parseColor("#60064E3B")
        ),
        AppColorTheme(
            id = "gold",
            name = "Emas Mewah",
            baseColor = Color.parseColor("#140E04"),
            blob1 = Color.parseColor("#7AA16207"),
            blob2 = Color.parseColor("#66CA8A04"),
            blob3 = Color.parseColor("#60473008")
        ),
        AppColorTheme(
            id = "monochrome",
            name = "Perak Monokrom",
            baseColor = Color.parseColor("#0B0B0F"),
            blob1 = Color.parseColor("#6652525B"),
            blob2 = Color.parseColor("#553F3F46"),
            blob3 = Color.parseColor("#5571717A")
        )
    )

    fun selectTheme(themeId: String) {
        _selectedThemeId.value = themeId
        prefs.edit().putString(KEY_THEME_ID, themeId).apply()
    }

    fun getActiveTheme(): AppColorTheme {
        return themes.firstOrNull { it.id == _selectedThemeId.value } ?: themes.first()
    }

    fun applyToBackgroundView(target: View) {
        val theme = getActiveTheme()
        if (target is AmbientGradientView) {
            target.setThemePalette(theme.baseColor, theme.blob1, theme.blob2, theme.blob3)
        } else {
            target.background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(theme.baseColor, theme.blob1, theme.baseColor)
            )
        }
    }

    companion object {
        private const val KEY_THEME_ID = "selected_app_theme_id"
    }
}
