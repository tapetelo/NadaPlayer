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
     * Load lyrics for [song] from a `.lrc` file next to the audio
     * file (same path with the extension replaced).
     * Returns null when no lyrics are found or the file cannot be read.
     */
    suspend fun loadForSong(song: Song): List<LrcLine>? = withContext(Dispatchers.IO) {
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

}
