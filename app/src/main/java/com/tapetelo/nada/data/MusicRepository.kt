package com.tapetelo.nada.data

import android.content.ContentUris
import android.content.Context
import android.media.MediaMetadataRetriever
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
        val deviceSongs = queryDeviceSongs()
        deviceSongs + demoSongs()
    }

    private fun queryDeviceSongs(): List<Song> {
        val songs = mutableListOf<Song>()
        val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.DATA,
            MediaStore.Audio.Media.DATE_ADDED
        )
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
                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val duration = cursor.getLong(durationCol)
                    if (duration <= 0L) continue
                    songs.add(
                        Song(
                            id = id,
                            title = cursor.getString(titleCol)?.takeIf { it.isNotBlank() }
                                ?: "Untitled",
                            artist = cursor.getString(artistCol)?.takeIf { it.isNotBlank() }
                                ?: "Unknown artist",
                            album = cursor.getString(albumCol)?.takeIf { it.isNotBlank() }
                                ?: "Unknown album",
                            albumId = cursor.getLong(albumIdCol),
                            durationMs = duration,
                            uri = ContentUris.withAppendedId(collection, id).toString(),
                            dataPath = cursor.getString(dataCol),
                            dateAdded = cursor.getLong(dateCol),
                            isDemo = false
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
                artist = "NadaPlayer",
                album = "Demo",
                albumId = 0L,
                durationMs = readAssetDurationMs(def.file) ?: def.fallbackMs,
                uri = "asset:///${def.file}",
                dataPath = null,
                dateAdded = 0L,
                isDemo = true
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
}
