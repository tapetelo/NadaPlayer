package com.tapetelo.nada.lyrics

import com.tapetelo.nada.data.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** One timed lyric line. */
data class LrcLine(val timeMs: Long, val text: String)

/**
 * Parser + loader for local synced lyrics (.lrc files).
 *
 * Supported line format: `[mm:ss.xx]lyric text` (also `[mm:ss]` and
 * `[mm:ss.xxx]`). Multiple timestamps on one line are expanded.
 * Metadata tags such as `[ar:...]` / `[ti:...]` are ignored.
 */
object LrcParser {

    private val timeTagRegex = Regex("""\[(\d{1,2}):(\d{2})(?:[.:](\d{1,3}))?]""")

    /** Parse raw .lrc text into sorted timed lines. */
    fun parse(raw: String): List<LrcLine> {
        val lines = mutableListOf<LrcLine>()
        raw.lineSequence().forEach { rawLine ->
            val matches = timeTagRegex.findAll(rawLine).toList()
            if (matches.isEmpty()) return@forEach
            val text = rawLine.replace(timeTagRegex, "").trim()
            if (text.isEmpty()) return@forEach
            matches.forEach { match ->
                val minutes = match.groupValues[1].toLongOrNull() ?: 0L
                val seconds = match.groupValues[2].toLongOrNull() ?: 0L
                val fractionRaw = match.groupValues[3]
                val fractionMs = when (fractionRaw.length) {
                    0 -> 0L
                    1 -> fractionRaw.toLong() * 100L
                    2 -> fractionRaw.toLong() * 10L
                    else -> fractionRaw.take(3).toLong()
                }
                val timeMs = minutes * 60_000L + seconds * 1_000L + fractionMs
                lines.add(LrcLine(timeMs = timeMs, text = text))
            }
        }
        return lines.sortedBy { it.timeMs }
    }

    /** Index of the line active at [positionMs], or -1 before the first line. */
    fun activeIndex(lines: List<LrcLine>, positionMs: Long): Int {
        var index = -1
        for (i in lines.indices) {
            if (lines[i].timeMs <= positionMs) index = i else break
        }
        return index
    }

    /**
     * Load lyrics for [song]:
     * - demo songs use built-in sample lyrics,
     * - device songs look for a `.lrc` file next to the audio file
     *   (same path with the extension replaced).
     * Returns null when no lyrics are found or the file cannot be read.
     */
    suspend fun loadForSong(song: Song): List<LrcLine>? = withContext(Dispatchers.IO) {
        if (song.isDemo) {
            return@withContext demoLyrics(song.id)?.let { parse(it) }
        }
        val path = song.dataPath ?: return@withContext null
        val lrcPath = path.substringBeforeLast('.', path) + ".lrc"
        try {
            val file = File(lrcPath)
            if (!file.exists() || !file.canRead()) return@withContext null
            val parsed = parse(file.readText())
            parsed.takeIf { it.isNotEmpty() }
        } catch (_: Exception) {
            null
        }
    }

    private fun demoLyrics(songId: Long): String? = when (songId) {
        -1L -> """
            [00:00.00]Twilight falls so slowly
            [00:04.00]On a glowing horizon
            [00:08.00]A little tune is playing
            [00:12.00]Bringing feelings home
            [00:16.00]Stars begin to sparkle
            [00:20.00]In the quiet evening sky
            [00:24.00]Listen, this is our melody
            [00:28.00]Spinning on and on
            [00:32.00]As the twilight says goodbye
        """.trimIndent()
        -2L -> """
            [00:00.00]Morning comes to greet us
            [00:04.00]Little steps are starting
            [00:08.00]Dew upon the leaves
            [00:12.00]Shining in the sunlight
            [00:16.00]Come on, walk with me
            [00:20.00]This day belongs to us
            [00:24.00]The morning tune is singing
            [00:28.00]With every step we take
        """.trimIndent()
        -3L -> """
            [00:00.00]Raindrops on the window
            [00:04.00]Tapping out a rhythm
            [00:08.00]Warm coffee on the table
            [00:12.00]And my favorite song
            [00:16.00]Let the rain tell stories
            [00:20.00]Of a distant longing
            [00:24.00]The melody keeps playing
            [00:28.00]Until the rain is gone
        """.trimIndent()
        else -> null
    }
}
