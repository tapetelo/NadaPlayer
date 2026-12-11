package com.tapetelo.nada.data

import android.content.ContentUris
import android.net.Uri

/**
 * Model lagu NadaPlayer.
 *
 * [uri] adalah URI yang bisa diputar ExoPlayer:
 * - lagu perangkat: "content://media/external/audio/media/<id>"
 * - lagu demo     : "asset:///demo1.wav" (didukung ExoPlayer)
 *
 * [dataPath] adalah path file asli (kolom DATA MediaStore) bila tersedia,
 * dipakai untuk mencari file lirik .lrc di samping file musik.
 */
data class Song(
    val id: Long,
    val title: String,
    val artist: String,
    val album: String,
    val albumId: Long,
    val durationMs: Long,
    val uri: String,
    val dataPath: String?,
    val dateAdded: Long,
    val isDemo: Boolean
) {
    /** URI sampul album dari MediaStore, null untuk lagu demo. */
    val coverUri: Uri?
        get() = if (isDemo || albumId <= 0L) null
        else ContentUris.withAppendedId(ALBUM_ART_BASE_URI, albumId)

    /** URI siap pakai untuk ExoPlayer / Coil. */
    val mediaUri: Uri get() = Uri.parse(uri)

    companion object {
        private val ALBUM_ART_BASE_URI: Uri =
            Uri.parse("content://media/external/audio/albumart")
    }
}

/** Grup album untuk tab Album. */
data class AlbumGroup(
    val albumId: Long,
    val name: String,
    val artist: String,
    val songs: List<Song>
) {
    val coverUri: Uri? get() = songs.firstOrNull()?.coverUri
    val totalDurationMs: Long get() = songs.sumOf { it.durationMs }
}

/** Grup artis untuk tab Artis. */
data class ArtistGroup(
    val name: String,
    val songs: List<Song>
) {
    val albumCount: Int get() = songs.map { it.album }.distinct().size
    val coverUri: Uri? get() = songs.firstOrNull()?.coverUri
}

/** Mode pengurutan daftar lagu. */
enum class SortMode(val label: String) {
    JUDUL("Title"),
    ARTIS("Artist"),
    TERBARU("Recently added"),
    DURASI("Duration")
}

/** Urutkan daftar lagu sesuai [mode]. */
fun List<Song>.sortedByMode(mode: SortMode): List<Song> = when (mode) {
    SortMode.JUDUL -> sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title })
    SortMode.ARTIS -> sortedWith(
        compareBy<Song>(String.CASE_INSENSITIVE_ORDER) { it.artist }
            .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title }
    )
    SortMode.TERBARU -> sortedByDescending { it.dateAdded }
    SortMode.DURASI -> sortedByDescending { it.durationMs }
}

/** Saring lagu berdasarkan kata kunci (judul, artis, atau album). */
fun List<Song>.filteredBy(query: String): List<Song> {
    val q = query.trim().lowercase()
    if (q.isEmpty()) return this
    return filter {
        it.title.lowercase().contains(q) ||
            it.artist.lowercase().contains(q) ||
            it.album.lowercase().contains(q)
    }
}

/** Kelompokkan lagu per album (nama album sebagai kunci agar demo menyatu). */
fun List<Song>.groupAlbums(): List<AlbumGroup> =
    groupBy { it.album.ifBlank { "Unknown album" } }
        .map { (name, songs) ->
            AlbumGroup(
                albumId = songs.first().albumId,
                name = name,
                artist = songs.map { it.artist }.distinct().joinToString(", "),
                songs = songs.sortedByMode(SortMode.JUDUL)
            )
        }
        .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })

/** Kelompokkan lagu per artis. */
fun List<Song>.groupArtists(): List<ArtistGroup> =
    groupBy { it.artist.ifBlank { "Unknown artist" } }
        .map { (name, songs) ->
            ArtistGroup(name = name, songs = songs.sortedByMode(SortMode.JUDUL))
        }
        .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })
