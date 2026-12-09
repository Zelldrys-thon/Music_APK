package com.auralis.music.ui.poster

import android.graphics.Bitmap
import android.graphics.Color

data class PosterTheme(
    val id: String,
    val name: String,
    val startColor: Int,
    val midColor: Int,
    val endColor: Int,
    val accentGlowColor: Int,
    val floorFadeColor: Int
) {
    companion object {
        val ALL: List<PosterTheme> = listOf(
            PosterTheme(
                id = "studio_hitam",
                name = "Studio Hitam",
                startColor = Color.parseColor("#0A0A10"),
                midColor = Color.parseColor("#1E1B2E"),
                endColor = Color.parseColor("#06060A"),
                accentGlowColor = Color.parseColor("#558B5CF6"),
                floorFadeColor = Color.parseColor("#08080D")
            ),
            PosterTheme(
                id = "merah_konser",
                name = "Merah Konser",
                startColor = Color.parseColor("#2A0510"),
                midColor = Color.parseColor("#9B1C31"),
                endColor = Color.parseColor("#120308"),
                accentGlowColor = Color.parseColor("#66FB7185"),
                floorFadeColor = Color.parseColor("#16040A")
            ),
            PosterTheme(
                id = "biru_neon",
                name = "Biru Neon",
                startColor = Color.parseColor("#06142E"),
                midColor = Color.parseColor("#1D4ED8"),
                endColor = Color.parseColor("#040B1A"),
                accentGlowColor = Color.parseColor("#6638BDF8"),
                floorFadeColor = Color.parseColor("#050D1E")
            ),
            PosterTheme(
                id = "ungu_galaksi",
                name = "Ungu Galaksi",
                startColor = Color.parseColor("#120B2E"),
                midColor = Color.parseColor("#6D28D9"),
                endColor = Color.parseColor("#0A061A"),
                accentGlowColor = Color.parseColor("#66C084FC"),
                floorFadeColor = Color.parseColor("#0D0820")
            ),
            PosterTheme(
                id = "emas_mewah",
                name = "Emas Mewah",
                startColor = Color.parseColor("#1E1505"),
                midColor = Color.parseColor("#A16207"),
                endColor = Color.parseColor("#100B02"),
                accentGlowColor = Color.parseColor("#66FACC15"),
                floorFadeColor = Color.parseColor("#130D03")
            ),
            PosterTheme(
                id = "senja_tropis",
                name = "Senja Tropis",
                startColor = Color.parseColor("#2A0F1D"),
                midColor = Color.parseColor("#C2410C"),
                endColor = Color.parseColor("#140810"),
                accentGlowColor = Color.parseColor("#66FB923C"),
                floorFadeColor = Color.parseColor("#180A12")
            ),
            PosterTheme(
                id = "hijau_zamrud",
                name = "Hijau Zamrud",
                startColor = Color.parseColor("#052018"),
                midColor = Color.parseColor("#059669"),
                endColor = Color.parseColor("#03100C"),
                accentGlowColor = Color.parseColor("#6634D399"),
                floorFadeColor = Color.parseColor("#04140F")
            ),
            PosterTheme(
                id = "pink_synthwave",
                name = "Pink Synthwave",
                startColor = Color.parseColor("#240826"),
                midColor = Color.parseColor("#DB2777"),
                endColor = Color.parseColor("#120416"),
                accentGlowColor = Color.parseColor("#66F472B6"),
                floorFadeColor = Color.parseColor("#16051A")
            ),
            PosterTheme(
                id = "es_arktik",
                name = "Es Arktik",
                startColor = Color.parseColor("#0B1E2D"),
                midColor = Color.parseColor("#0284C7"),
                endColor = Color.parseColor("#06121C"),
                accentGlowColor = Color.parseColor("#667DD3FC"),
                floorFadeColor = Color.parseColor("#071520")
            ),
            PosterTheme(
                id = "pelangi_aurora",
                name = "Pelangi Aurora",
                startColor = Color.parseColor("#0C182B"),
                midColor = Color.parseColor("#7C3AED"),
                endColor = Color.parseColor("#092722"),
                accentGlowColor = Color.parseColor("#662DD4BF"),
                floorFadeColor = Color.parseColor("#091B20")
            ),
            PosterTheme(
                id = "oranye_api",
                name = "Oranye Api",
                startColor = Color.parseColor("#240C04"),
                midColor = Color.parseColor("#EA580C"),
                endColor = Color.parseColor("#120602"),
                accentGlowColor = Color.parseColor("#66FDBA74"),
                floorFadeColor = Color.parseColor("#160703")
            ),
            PosterTheme(
                id = "perak_monokrom",
                name = "Perak Monokrom",
                startColor = Color.parseColor("#18181B"),
                midColor = Color.parseColor("#52525B"),
                endColor = Color.parseColor("#09090B"),
                accentGlowColor = Color.parseColor("#55E4E4E7"),
                floorFadeColor = Color.parseColor("#0B0B0E")
            )
        )
    }
}

enum class PosterCardStyle(val label: String, val isVipOnly: Boolean) {
    SEMI_3D_GLASS("Semi-3D", false),
    NEON_GLOW("Neon Glow", true),
    VINYL_FRAME("Vinyl", true),
    MINIMAL_CLEAN("Minimal", true)
}

data class PosterMusicCard(
    val slotId: String,
    val slotNumber: Int,
    val trackId: String = "",
    val title: String = "",
    val artist: String = "",
    val coverUrl: String = "",
    val coverBitmap: Bitmap? = null,
    val normX: Float,
    val normY: Float,
    val scale: Float = 1.0f,
    val baseRotationDeg: Float = 0f,
    val rotXDeg: Float = 4.5f,
    val rotYDeg: Float? = null,
    val opacity: Float = 1.0f,
    val floatPhase: Float = 0f
) {
    val hasTrack: Boolean get() = trackId.isNotBlank() && title.isNotBlank()
}

data class PosterVideoSettings(
    val durationSec: Int = 10,
    val motionFrequency: Float = 1.0f,
    val cardStyle: PosterCardStyle = PosterCardStyle.SEMI_3D_GLASS,
    val customBgBitmap: Bitmap? = null,
    val audioUri: String? = null,
    val audioTitle: String = "",
    val audioStartSec: Int = 0
)

data class PosterPhotoLayer(
    val rawBitmap: Bitmap? = null,
    val cutoutBitmap: Bitmap? = null,
    val autoRemoveBg: Boolean = true,
    val normX: Float = 0.50f,
    val normY: Float = 0.62f,
    val scale: Float = 1.0f
) {
    val hasPhoto: Boolean get() = rawBitmap != null
    val activeBitmap: Bitmap? get() = if (autoRemoveBg) (cutoutBitmap ?: rawBitmap) else rawBitmap
}

sealed class PosterLayerSelection {
    data object None : PosterLayerSelection()
    data object Photo : PosterLayerSelection()
    data class MusicCard(val slotId: String) : PosterLayerSelection()
}
