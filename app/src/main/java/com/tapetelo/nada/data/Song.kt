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
    val isDemo: Boolean,
    /** Folder lagu (path relatif MediaStore, mis. "Music/Download"). Demo = "Demo". */
    val folderPath: String = "",
    /** Genre dari MediaStore (tabel Genres / kolom GENRE). Kosong = tidak ada data genre. */
    val genre: String = ""
) {
    /** Nama folder untuk ditampilkan (segmen terakhir path). */
    val folderName: String
        get() = when {
            isDemo -> "Demo"
            folderPath.isBlank() -> "Internal storage"
            else -> folderPath.trim('/').substringAfterLast('/').ifBlank { "Internal storage" }
        }

    /** Path folder untuk subjudul daftar folder. */
    val folderDisplayPath: String
        get() = when {
            isDemo -> "Built-in demo tracks"
            folderPath.isBlank() -> "Internal storage"
            else -> folderPath.trim('/')
        }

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

/** Grup folder untuk tab Folders. */
data class FolderGroup(
    /** Kunci unik folder (path ternormalisasi, atau "Demo"). */
    val path: String,
    val name: String,
    val displayPath: String,
    val songs: List<Song>
) {
    val coverUri: Uri? get() = songs.firstOrNull()?.coverUri
    val totalDurationMs: Long get() = songs.sumOf { it.durationMs }
}

/**
 * Bersihkan metadata MediaStore: nilai kosong atau "<unknown>"
 * ditampilkan sebagai label ramah (mis. "Unknown artist").
 */
fun String?.cleanMeta(fallback: String): String {
    val value = this?.trim().orEmpty()
    return if (value.isEmpty() || value.equals("<unknown>", ignoreCase = true)) {
        fallback
    } else {
        value
    }
}

/** Grup artis untuk tab Artis. */
data class ArtistGroup(
    val name: String,
    val songs: List<Song>
) {
    val albumCount: Int get() = songs.map { it.album }.distinct().size
    val coverUri: Uri? get() = songs.firstOrNull()?.coverUri
}

/** Grup genre untuk tab Genres. */
data class GenreGroup(
    val name: String,
    val songs: List<Song>
) {
    val coverUri: Uri? get() = songs.firstOrNull()?.coverUri
    val totalDurationMs: Long get() = songs.sumOf { it.durationMs }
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
    SortMode.JUDUL -> sortedBy { it.title.lowercase() }
    SortMode.ARTIS -> sortedWith(
        compareBy<Song> { it.artist.lowercase() }.thenBy { it.title.lowercase() }
    )
    SortMode.TERBARU -> sortedByDescending { it.dateAdded }
    SortMode.DURASI -> sortedByDescending { it.durationMs }
}

/** Saring lagu berdasarkan kata kunci (judul, artis, album, folder, genre). */
fun List<Song>.filteredBy(query: String): List<Song> {
    val q = query.trim().lowercase()
    if (q.isEmpty()) return this
    return filter {
        it.title.lowercase().contains(q) ||
            it.artist.lowercase().contains(q) ||
            it.album.lowercase().contains(q) ||
            it.folderName.lowercase().contains(q) ||
            it.folderDisplayPath.lowercase().contains(q) ||
            it.genre.lowercase().contains(q)
    }
}

/** Kelompokkan lagu per album (nama album sebagai kunci agar demo menyatu). */
fun List<Song>.groupAlbums(): List<AlbumGroup> =
    groupBy { it.album.cleanMeta("Unknown album") }
        .map { (name, songs) ->
            AlbumGroup(
                albumId = songs.first().albumId,
                name = name,
                artist = songs.map { it.artist.cleanMeta("Unknown artist") }
                    .distinct().joinToString(", "),
                songs = songs.sortedByMode(SortMode.JUDUL)
            )
        }
        .sortedBy { it.name.lowercase() }

/** Kelompokkan lagu per artis. */
fun List<Song>.groupArtists(): List<ArtistGroup> =
    groupBy { it.artist.cleanMeta("Unknown artist") }
        .map { (name, songs) ->
            ArtistGroup(name = name, songs = songs.sortedByMode(SortMode.JUDUL))
        }
        .sortedBy { it.name.lowercase() }

/** Kelompokkan lagu per folder, urut berdasarkan nama folder. */
fun List<Song>.groupFolders(): List<FolderGroup> =
    groupBy { song ->
        if (song.isDemo) "Demo" else song.folderPath.trim('/').ifBlank { "" }
    }
        .map { (path, songs) ->
            val first = songs.first()
            FolderGroup(
                path = path,
                name = first.folderName,
                displayPath = first.folderDisplayPath,
                songs = songs.sortedByMode(SortMode.JUDUL)
            )
        }
        .sortedWith(
            compareBy<FolderGroup> { it.name.lowercase() }
                .thenBy { it.displayPath.lowercase() }
        )

/**
 * Kelompokkan lagu per genre.
 *
 * Bila tidak ada satu pun lagu dengan data genre, hasilnya kosong
 * (layar Genres menampilkan empty state). Bila sebagian lagu punya
 * genre, lagu tanpa genre dikumpulkan sebagai "Unknown genre"
 * (di urutan terakhir).
 */
fun List<Song>.groupGenres(): List<GenreGroup> {
    val withGenre = filter { it.genre.cleanMeta("").isNotEmpty() }
    if (withGenre.isEmpty()) return emptyList()
    val groups = withGenre
        .groupBy { it.genre.cleanMeta("Unknown genre") }
        .map { (name, songs) ->
            GenreGroup(name = name, songs = songs.sortedByMode(SortMode.JUDUL))
        }
        .sortedBy { it.name.lowercase() }
        .toMutableList()
    val withoutGenre = filter { it.genre.cleanMeta("").isEmpty() }
    if (withoutGenre.isNotEmpty()) {
        groups.add(
            GenreGroup(
                name = "Unknown genre",
                songs = withoutGenre.sortedByMode(SortMode.JUDUL)
            )
        )
    }
    return groups
}
