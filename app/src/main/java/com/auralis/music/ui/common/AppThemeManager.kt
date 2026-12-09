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
    val colors: IntArray,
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
            colors = intArrayOf(
                Color.parseColor("#0A0914"),
                Color.parseColor("#181332"),
                Color.parseColor("#0D0B18")
            ),
            isVipOnly = false
        ),
        AppColorTheme(
            id = "crimson",
            name = "Merah Konser",
            colors = intArrayOf(
                Color.parseColor("#1C060E"),
                Color.parseColor("#4C0D21"),
                Color.parseColor("#0E0408")
            )
        ),
        AppColorTheme(
            id = "neon_blue",
            name = "Biru Neon",
            colors = intArrayOf(
                Color.parseColor("#050F24"),
                Color.parseColor("#0F2D6B"),
                Color.parseColor("#040914")
            )
        ),
        AppColorTheme(
            id = "emerald",
            name = "Hijau Zamrud",
            colors = intArrayOf(
                Color.parseColor("#041A13"),
                Color.parseColor("#084734"),
                Color.parseColor("#030D0A")
            )
        ),
        AppColorTheme(
            id = "gold",
            name = "Emas Mewah",
            colors = intArrayOf(
                Color.parseColor("#171004"),
                Color.parseColor("#473008"),
                Color.parseColor("#0C0802")
            )
        ),
        AppColorTheme(
            id = "monochrome",
            name = "Perak Monokrom",
            colors = intArrayOf(
                Color.parseColor("#121216"),
                Color.parseColor("#2A2A32"),
                Color.parseColor("#08080A")
            )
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
        target.background = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            theme.colors
        )
    }

    companion object {
        private const val KEY_THEME_ID = "selected_app_theme_id"
    }
}
