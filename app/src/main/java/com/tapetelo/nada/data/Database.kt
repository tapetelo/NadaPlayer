package com.tapetelo.nada.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

// ---------------------------------------------------------------------------
// Entities
// ---------------------------------------------------------------------------

/** Lagu favorit pengguna. */
@Entity(tableName = "favorites")
data class Favorite(
    @PrimaryKey val songId: Long,
    val addedAt: Long = System.currentTimeMillis()
)

/** Playlist buatan pengguna. */
@Entity(tableName = "playlists")
data class Playlist(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val createdAt: Long = System.currentTimeMillis()
)

/** Keanggotaan lagu dalam playlist, berurutan menurut [position]. */
@Entity(tableName = "playlist_songs", primaryKeys = ["playlistId", "songId"])
data class PlaylistSong(
    val playlistId: Long,
    val songId: Long,
    val position: Int
)

/** Riwayat pemutaran: jumlah putar + waktu terakhir diputar. */
@Entity(tableName = "play_history")
data class PlayHistory(
    @PrimaryKey val songId: Long,
    val playCount: Int = 0,
    val lastPlayedAt: Long = System.currentTimeMillis()
)

// ---------------------------------------------------------------------------
// DAO
// ---------------------------------------------------------------------------

@Dao
interface FavoriteDao {
    @Query("SELECT * FROM favorites ORDER BY addedAt DESC")
    fun observeAll(): Flow<List<Favorite>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(favorite: Favorite)

    @Query("DELETE FROM favorites WHERE songId = :songId")
    suspend fun delete(songId: Long)

    /** Hapus sisa lagu bawaan versi lama (id negatif). */
    @Query("DELETE FROM favorites WHERE songId < 0")
    suspend fun deleteNegativeSongIds()
}

@Dao
interface PlaylistDao {
    @Query("SELECT * FROM playlists ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<Playlist>>

    @Query("SELECT * FROM playlist_songs ORDER BY playlistId ASC, position ASC")
    fun observeAllSongs(): Flow<List<PlaylistSong>>

    @Insert
    suspend fun insertPlaylist(playlist: Playlist): Long

    @Update
    suspend fun updatePlaylist(playlist: Playlist)

    @Query("DELETE FROM playlists WHERE id = :playlistId")
    suspend fun deletePlaylist(playlistId: Long)

    @Query("DELETE FROM playlist_songs WHERE playlistId = :playlistId")
    suspend fun deleteAllSongsOf(playlistId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSong(entry: PlaylistSong)

    @Query("DELETE FROM playlist_songs WHERE playlistId = :playlistId AND songId = :songId")
    suspend fun deleteSong(playlistId: Long, songId: Long)

    @Query("DELETE FROM playlist_songs WHERE songId = :songId")
    suspend fun deleteSongEverywhere(songId: Long)

    /** Hapus sisa lagu bawaan versi lama (id negatif). */
    @Query("DELETE FROM playlist_songs WHERE songId < 0")
    suspend fun deleteNegativeSongIds()

    @Query("SELECT COALESCE(MAX(position), -1) FROM playlist_songs WHERE playlistId = :playlistId")
    suspend fun maxPosition(playlistId: Long): Int
}

@Dao
interface PlayHistoryDao {
    @Query("SELECT * FROM play_history ORDER BY lastPlayedAt DESC")
    fun observeAll(): Flow<List<PlayHistory>>

    @Query("SELECT * FROM play_history WHERE songId = :songId LIMIT 1")
    suspend fun getBySong(songId: Long): PlayHistory?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(history: PlayHistory)

    @Query("DELETE FROM play_history")
    suspend fun clearAll()

    @Query("DELETE FROM play_history WHERE songId = :songId")
    suspend fun delete(songId: Long)

    /** Hapus sisa lagu bawaan versi lama (id negatif). */
    @Query("DELETE FROM play_history WHERE songId < 0")
    suspend fun deleteNegativeSongIds()
}

// ---------------------------------------------------------------------------
// Database
// ---------------------------------------------------------------------------

@Database(
    entities = [Favorite::class, Playlist::class, PlaylistSong::class, PlayHistory::class],
    version = 1,
    exportSchema = false
)
abstract class NadaDatabase : RoomDatabase() {
    abstract fun favoriteDao(): FavoriteDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun playHistoryDao(): PlayHistoryDao

    companion object {
        @Volatile
        private var instance: NadaDatabase? = null

        fun get(context: Context): NadaDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    NadaDatabase::class.java,
                    "nada.db"
                ).build().also { instance = it }
            }
    }
}
