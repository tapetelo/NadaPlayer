package com.tapetelo.nada.data

import android.content.ContentUris
import android.content.Context
import android.media.MediaMetadataRetriever
import android.os.Build
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

/**
 * Sumber data NadaPlayer:
 * - pustaka musik perangkat via MediaStore,
 * - lagu demo dari assets (selalu tersedia, walau izin audio ditolak),
 * - favorit / playlist / riwayat via Room (diekspos sebagai Flow).
 */
class MusicRepository(context: Context) {

    private val appContext: Context = context.applicationContext
    private val db: NadaDatabase = NadaDatabase.get(appContext)

    // -----------------------------------------------------------------------
    // Pustaka perangkat
    // -----------------------------------------------------------------------

    /** Muat semua lagu dari MediaStore + lagu demo. */
    suspend fun loadSongs(): List<Song> = withContext(Dispatchers.IO) {
        val genreBySongId = queryGenreBySongId()
        val deviceSongs = queryDeviceSongs().map { song ->
            val genre = genreBySongId[song.id]
                ?: song.genre.takeIf { it.isNotBlank() }
                ?: ""
            if (genre == song.genre) song else song.copy(genre = genre)
        }
        deviceSongs + demoSongs()
    }

    /**
     * Peta songId -> nama genre dari tabel MediaStore.Audio.Genres
     * beserta members-nya. Bila perangkat tidak menyediakan data genre
     * (atau query gagal), hasilnya kosong dan kolom GENRE per lagu
     * (API 30+) dipakai sebagai cadangan di [queryDeviceSongs].
     */
    private fun queryGenreBySongId(): Map<Long, String> {
        val result = mutableMapOf<Long, String>()
        try {
            val genresUri = MediaStore.Audio.Genres.EXTERNAL_CONTENT_URI
            val genreProjection = arrayOf(
                MediaStore.Audio.Genres._ID,
                MediaStore.Audio.Genres.NAME
            )
            appContext.contentResolver.query(
                genresUri, genreProjection, null, null, null
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Genres._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Genres.NAME)
                while (cursor.moveToNext()) {
                    val genreId = cursor.getLong(idCol)
                    val genreName = cursor.getString(nameCol).cleanMeta("")
                    if (genreName.isEmpty()) continue
                    val membersUri = MediaStore.Audio.Genres.Members
                        .getContentUri("external", genreId)
                    try {
                        appContext.contentResolver.query(
                            membersUri,
                            arrayOf(MediaStore.Audio.Genres.Members.AUDIO_ID),
                            null, null, null
                        )?.use { members ->
                            val audioIdCol = members.getColumnIndexOrThrow(
                                MediaStore.Audio.Genres.Members.AUDIO_ID
                            )
                            while (members.moveToNext()) {
                                val audioId = members.getLong(audioIdCol)
                                // Genre pertama yang ditemukan menang.
                                if (audioId !in result) {
                                    result[audioId] = genreName
                                }
                            }
                        }
                    } catch (_: Exception) {
                        // Genre ini dilewati; genre lain tetap diproses.
                    }
                }
            }
        } catch (_: Exception) {
            return emptyMap()
        }
        return result
    }

    private fun queryDeviceSongs(): List<Song> {
        val songs = mutableListOf<Song>()
        val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val projection = buildList {
            add(MediaStore.Audio.Media._ID)
            add(MediaStore.Audio.Media.TITLE)
            add(MediaStore.Audio.Media.ARTIST)
            add(MediaStore.Audio.Media.ALBUM)
            add(MediaStore.Audio.Media.ALBUM_ID)
            add(MediaStore.Audio.Media.DURATION)
            add(MediaStore.Audio.Media.DATA)
            add(MediaStore.Audio.Media.DATE_ADDED)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Audio.Media.RELATIVE_PATH)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                add(MediaStore.Audio.Media.GENRE)
            }
        }.toTypedArray()
        val selection = "${MediaStore.Audio.Media.IS_MUSIC} = 1"
        val sortOrder = "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"
        try {
            appContext.contentResolver.query(
                collection, projection, selection, null, sortOrder
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
                val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val dataCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
                val relativePathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.RELATIVE_PATH)
                } else {
                    -1
                }
                val genreCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.GENRE)
                } else {
                    -1
                }
                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val duration = cursor.getLong(durationCol)
                    if (duration <= 0L) continue
                    val dataPath = cursor.getString(dataCol)
                    val relativePath = if (relativePathCol >= 0) {
                        cursor.getString(relativePathCol)
                    } else {
                        null
                    }
                    songs.add(
                        Song(
                            id = id,
                            title = cursor.getString(titleCol).cleanMeta("Untitled"),
                            artist = cursor.getString(artistCol).cleanMeta("Unknown artist"),
                            album = cursor.getString(albumCol).cleanMeta("Unknown album"),
                            albumId = cursor.getLong(albumIdCol),
                            durationMs = duration,
                            uri = ContentUris.withAppendedId(collection, id).toString(),
                            dataPath = dataPath,
                            dateAdded = cursor.getLong(dateCol),
                            isDemo = false,
                            folderPath = deriveFolderPath(relativePath, dataPath),
                            genre = if (genreCol >= 0) {
                                cursor.getString(genreCol).cleanMeta("")
                            } else {
                                ""
                            }
                        )
                    )
                }
            }
        } catch (_: SecurityException) {
            // Izin audio belum diberikan — pustaka perangkat kosong,
            // lagu demo tetap tersedia.
            return emptyList()
        } catch (_: Exception) {
            return emptyList()
        }
        return songs
    }

    /**
     * Turunkan path folder lagu untuk kategori Folders.
     * Utamakan RELATIVE_PATH (API 29+, mis. "Music/Download/");
     * bila tidak ada, pakai folder induk dari kolom DATA dan
     * rapikan prefix penyimpanan internal bila dikenali.
     */
    private fun deriveFolderPath(relativePath: String?, dataPath: String?): String {
        val relative = relativePath?.trim()?.trim('/')?.replace('\\', '/').orEmpty()
        if (relative.isNotEmpty()) return relative
        val parent = dataPath?.substringBeforeLast('/', "")?.trim().orEmpty()
        if (parent.isEmpty()) return ""
        val normalized = parent.replace('\\', '/')
        val internalMarker = "/storage/emulated/0/"
        val markerIndex = normalized.indexOf(internalMarker)
        return if (markerIndex >= 0) {
            normalized.substring(markerIndex + internalMarker.length).trim('/')
        } else {
            normalized.trim('/')
        }
    }

    // -----------------------------------------------------------------------
    // Lagu demo (assets)
    // -----------------------------------------------------------------------

    private data class DemoDef(val file: String, val title: String, val fallbackMs: Long)

    private val demoDefs = listOf(
        DemoDef("demo1.wav", "Demo — Sunset Tune", 36_000L),
        DemoDef("demo2.wav", "Demo — Morning Steps", 38_000L),
        DemoDef("demo3.wav", "Demo — Gentle Rain", 34_000L)
    )

    private fun demoSongs(): List<Song> =
        demoDefs.mapIndexed { index, def ->
            Song(
                id = -(index + 1).toLong(),
                title = def.title,
                artist = "Nada Player",
                album = "Demo",
                albumId = 0L,
                durationMs = readAssetDurationMs(def.file) ?: def.fallbackMs,
                uri = "asset:///${def.file}",
                dataPath = null,
                dateAdded = 0L,
                isDemo = true,
                folderPath = "Demo",
                genre = "Demo"
            )
        }

    /** Baca durasi file asset via MediaMetadataRetriever; null bila gagal. */
    private fun readAssetDurationMs(fileName: String): Long? {
        val retriever = MediaMetadataRetriever()
        return try {
            appContext.assets.openFd(fileName).use { afd ->
                retriever.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
            }
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()
                ?.takeIf { it > 0L }
        } catch (_: Exception) {
            null
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
                // abaikan
            }
        }
    }

    // -----------------------------------------------------------------------
    // Favorit
    // -----------------------------------------------------------------------

    fun observeFavorites(): Flow<List<Favorite>> = db.favoriteDao().observeAll()

    suspend fun addFavorite(songId: Long) =
        db.favoriteDao().insert(Favorite(songId = songId))

    suspend fun removeFavorite(songId: Long) =
        db.favoriteDao().delete(songId)

    // -----------------------------------------------------------------------
    // Playlist
    // -----------------------------------------------------------------------

    fun observePlaylists(): Flow<List<Playlist>> = db.playlistDao().observeAll()

    fun observePlaylistSongs(): Flow<List<PlaylistSong>> =
        db.playlistDao().observeAllSongs()

    suspend fun createPlaylist(name: String): Long =
        db.playlistDao().insertPlaylist(Playlist(name = name.trim()))

    suspend fun renamePlaylist(playlist: Playlist, newName: String) =
        db.playlistDao().updatePlaylist(playlist.copy(name = newName.trim()))

    suspend fun deletePlaylist(playlistId: Long) {
        db.playlistDao().deleteAllSongsOf(playlistId)
        db.playlistDao().deletePlaylist(playlistId)
    }

    suspend fun addToPlaylist(playlistId: Long, songId: Long) {
        val next = db.playlistDao().maxPosition(playlistId) + 1
        db.playlistDao().insertSong(
            PlaylistSong(playlistId = playlistId, songId = songId, position = next)
        )
    }

    suspend fun removeFromPlaylist(playlistId: Long, songId: Long) =
        db.playlistDao().deleteSong(playlistId, songId)

    // -----------------------------------------------------------------------
    // Riwayat putar
    // -----------------------------------------------------------------------

    fun observeHistory(): Flow<List<PlayHistory>> = db.playHistoryDao().observeAll()

    /** Catat satu pemutaran: tambah playCount, perbarui lastPlayedAt. */
    suspend fun recordPlay(songId: Long) {
        val dao = db.playHistoryDao()
        val existing = dao.getBySong(songId)
        dao.upsert(
            PlayHistory(
                songId = songId,
                playCount = (existing?.playCount ?: 0) + 1,
                lastPlayedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun clearHistory() = db.playHistoryDao().clearAll()

    // -----------------------------------------------------------------------
    // Penghapusan lagu
    // -----------------------------------------------------------------------

    /**
     * Hapus semua referensi lokal ke lagu yang file-nya sudah dihapus
     * dari perangkat: favorit, keanggotaan playlist, dan riwayat putar.
     */
    suspend fun removeSongReferences(songId: Long) {
        db.favoriteDao().delete(songId)
        db.playlistDao().deleteSongEverywhere(songId)
        db.playHistoryDao().delete(songId)
    }
}
