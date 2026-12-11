package com.tapetelo.nada.util

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.Color
import androidx.palette.graphics.Palette
import com.tapetelo.nada.data.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

/** Format durasi milidetik menjadi "m:ss" atau "h:mm:ss". */
fun formatDuration(ms: Long): String {
    val totalSec = (ms.coerceAtLeast(0L)) / 1000L
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val s = totalSec % 60L
    return if (h > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    } else {
        String.format(Locale.US, "%d:%02d", m, s)
    }
}

/** Format ringkas untuk header detail, mis. "12 lagu • 45 mnt". */
fun formatCountAndDuration(count: Int, totalMs: Long): String {
    val totalMin = totalMs / 60_000L
    val durText = if (totalMin >= 60L) {
        "${totalMin / 60L} hr ${totalMin % 60L} min"
    } else {
        "$totalMin min"
    }
    return "$count songs • $durText"
}

/**
 * Warna aksen hangat untuk lagu tanpa sampul, dipilih stabil dari
 * id lagu agar tiap lagu konsisten warnanya.
 */
fun placeholderAccentColor(song: Song): Color {
    val palette = listOf(
        Color(0xFFFF8A5B),
        Color(0xFFC9A227),
        Color(0xFFD96C33),
        Color(0xFFE8A33D)
    )
    val index = ((song.id % palette.size) + palette.size) % palette.size
    return palette[index.toInt()]
}

/**
 * Ekstrak warna dominan/vibrant dari sampul album memakai Palette.
 * Mengembalikan null bila sampul tidak tersedia.
 */
suspend fun extractCoverColor(context: Context, song: Song): Color? =
    withContext(Dispatchers.IO) {
        val coverUri = song.coverUri ?: return@withContext null
        try {
            val bitmap = context.contentResolver.openInputStream(coverUri)?.use { input ->
                BitmapFactory.decodeStream(input)
            } ?: return@withContext null
            val palette = Palette.from(bitmap).maximumColorCount(16).generate()
            val rgb = palette.getVibrantColor(
                palette.getDominantColor(0)
            )
            if (rgb == 0) null else Color(rgb)
        } catch (_: Exception) {
            null
        }
    }

/** Blend a cover color toward the warm retro palette (amber/brown). */
fun warmTint(color: Color): Color {
    val amber = Color(0xFFE8A33D)
    val brown = Color(0xFF2A1D13)
    fun mix(a: Color, b: Color, f: Float): Color = Color(
        red = a.red + (b.red - a.red) * f,
        green = a.green + (b.green - a.green) * f,
        blue = a.blue + (b.blue - a.blue) * f,
        alpha = 1f
    )
    // Soften saturation by pulling toward brown, then warm it with amber.
    return mix(mix(color, brown, 0.45f), amber, 0.18f)
}
