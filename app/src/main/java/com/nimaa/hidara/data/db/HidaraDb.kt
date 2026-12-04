package com.nimaa.hidara.data.db

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/** A song with how often and how long it was played in a period. */
data class SongStat(val songId: String, val plays: Int, val ms: Long)

data class HourStat(val hour: Int, val plays: Int)

data class DayStat(val day: String, val plays: Int)

data class PlaylistSummary(val id: Long, val name: String, val ytmId: String?, val thumbnail: String?, val count: Int)

@Dao
interface SongDao {
    @Query("SELECT * FROM songs WHERE id = :id")
    suspend fun get(id: String): SongEntity?

    @Query("SELECT * FROM songs WHERE id IN (:ids)")
    suspend fun getAll(ids: List<String>): List<SongEntity>

    @Query("SELECT * FROM songs WHERE id = :id")
    fun observe(id: String): Flow<SongEntity?>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfNew(song: SongEntity)

    /** Refresh what we know about a song without losing its like. */
    @Query(
        """UPDATE songs SET title = :title, artistNames = :artistNames, artistIds = :artistIds,
           albumTitle = COALESCE(:albumTitle, albumTitle), albumId = COALESCE(:albumId, albumId),
           durationMs = COALESCE(:durationMs, durationMs), thumbnail = COALESCE(:thumbnail, thumbnail)
           WHERE id = :id""",
    )
    suspend fun refresh(
        id: String, title: String, artistNames: String, artistIds: String,
        albumTitle: String?, albumId: String?, durationMs: Long?, thumbnail: String?,
    )

    @Query("UPDATE songs SET likedAt = :at WHERE id = :id")
    suspend fun setLiked(id: String, at: Long?)

    @Query("SELECT * FROM songs WHERE likedAt IS NOT NULL ORDER BY likedAt DESC")
    fun liked(): Flow<List<SongEntity>>

    @Query("SELECT id FROM songs WHERE likedAt IS NOT NULL")
    fun likedIds(): Flow<List<String>>
}

@Dao
interface PlayDao {
    @Insert
    suspend fun insert(play: PlayEntity)

    @Query(
        """SELECT s.* FROM songs s JOIN (SELECT songId, MAX(playedAt) AS lastPlayed FROM plays WHERE skipped = 0
           GROUP BY songId) p ON p.songId = s.id ORDER BY p.lastPlayed DESC LIMIT :limit""",
    )
    fun recentSongs(limit: Int): Flow<List<SongEntity>>

    @Query("SELECT * FROM plays ORDER BY playedAt DESC LIMIT :limit")
    fun recentPlays(limit: Int): Flow<List<PlayEntity>>

    @Query(
        """SELECT songId, COUNT(*) AS plays, SUM(msPlayed) AS ms FROM plays
           WHERE skipped = 0 AND playedAt >= :from AND playedAt < :to
           GROUP BY songId ORDER BY plays DESC, ms DESC""",
    )
    suspend fun songStats(from: Long, to: Long): List<SongStat>

    @Query(
        """SELECT CAST(strftime('%H', playedAt / 1000, 'unixepoch', 'localtime') AS INTEGER) AS hour, COUNT(*) AS plays
           FROM plays WHERE skipped = 0 AND playedAt >= :from AND playedAt < :to GROUP BY hour""",
    )
    suspend fun hours(from: Long, to: Long): List<HourStat>

    @Query(
        """SELECT strftime('%Y-%m-%d', playedAt / 1000, 'unixepoch', 'localtime') AS day, COUNT(*) AS plays
           FROM plays WHERE skipped = 0 AND playedAt >= :from AND playedAt < :to GROUP BY day ORDER BY day""",
    )
    suspend fun days(from: Long, to: Long): List<DayStat>

    @Query("SELECT COUNT(*) FROM plays WHERE skipped = 0 AND source = :source AND playedAt >= :from AND playedAt < :to")
    suspend fun countFrom(source: String, from: Long, to: Long): Int

    @Query("SELECT COUNT(*) FROM plays WHERE skipped = 0")
    fun totalPlays(): Flow<Int>
}

@Dao
interface PlaylistDao {
    @Query(
        """SELECT p.id, p.name, p.ytmId,
           COALESCE(p.thumbnail, (SELECT s.thumbnail FROM playlist_songs f JOIN songs s ON s.id = f.songId
             WHERE f.playlistId = p.id AND s.thumbnail IS NOT NULL ORDER BY f.position LIMIT 1)) AS thumbnail,
           COUNT(ps.songId) AS count FROM playlists p
           LEFT JOIN playlist_songs ps ON ps.playlistId = p.id GROUP BY p.id ORDER BY p.createdAt DESC""",
    )
    fun all(): Flow<List<PlaylistSummary>>

    @Query("SELECT * FROM playlists WHERE id = :id")
    fun observe(id: Long): Flow<PlaylistEntity?>

    @Insert
    suspend fun insert(playlist: PlaylistEntity): Long

    @Query("UPDATE playlists SET name = :name WHERE id = :id")
    suspend fun rename(id: Long, name: String)

    @Query("DELETE FROM playlists WHERE id = :id")
    suspend fun deletePlaylist(id: Long)

    @Query("DELETE FROM playlist_songs WHERE playlistId = :id")
    suspend fun clear(id: Long)

    @Insert
    suspend fun insertSongs(rows: List<PlaylistSongEntity>)

    @Query("SELECT s.* FROM playlist_songs ps JOIN songs s ON s.id = ps.songId WHERE ps.playlistId = :id ORDER BY ps.position")
    fun songs(id: Long): Flow<List<SongEntity>>

    @Query("SELECT songId FROM playlist_songs WHERE playlistId = :id ORDER BY position")
    suspend fun songIds(id: Long): List<String>

    @Transaction
    suspend fun replaceSongs(id: Long, songIds: List<String>) {
        clear(id)
        insertSongs(songIds.mapIndexed { i, songId -> PlaylistSongEntity(id, i, songId) })
    }

    @Transaction
    suspend fun delete(id: Long) {
        clear(id)
        deletePlaylist(id)
    }
}

@Dao
interface SavedDao {
    @Upsert
    suspend fun saveAlbum(album: SavedAlbumEntity)

    @Query("DELETE FROM saved_albums WHERE id = :id")
    suspend fun forgetAlbum(id: String)

    @Query("SELECT * FROM saved_albums ORDER BY savedAt DESC")
    fun albums(): Flow<List<SavedAlbumEntity>>

    @Query("SELECT EXISTS(SELECT 1 FROM saved_albums WHERE id = :id)")
    fun isAlbumSaved(id: String): Flow<Boolean>

    @Upsert
    suspend fun saveArtist(artist: SavedArtistEntity)

    @Query("DELETE FROM saved_artists WHERE id = :id")
    suspend fun forgetArtist(id: String)

    @Query("SELECT * FROM saved_artists ORDER BY savedAt DESC")
    fun artists(): Flow<List<SavedArtistEntity>>

    @Query("SELECT EXISTS(SELECT 1 FROM saved_artists WHERE id = :id)")
    fun isArtistSaved(id: String): Flow<Boolean>
}

@Dao
interface DownloadDao {
    @Upsert
    suspend fun put(download: DownloadEntity)

    @Query("SELECT * FROM downloads WHERE songId = :id")
    suspend fun get(id: String): DownloadEntity?

    @Query("SELECT * FROM downloads WHERE songId = :id")
    fun observe(id: String): Flow<DownloadEntity?>

    @Query("SELECT path FROM downloads WHERE songId = :id AND state = 'Done'")
    fun donePathBlocking(id: String): String?

    @Query("SELECT * FROM downloads ORDER BY addedAt DESC")
    fun all(): Flow<List<DownloadEntity>>

    @Query("SELECT s.* FROM downloads d JOIN songs s ON s.id = d.songId WHERE d.state = 'Done' ORDER BY d.addedAt DESC")
    fun doneSongs(): Flow<List<SongEntity>>

    @Query("DELETE FROM downloads WHERE songId = :id")
    suspend fun delete(id: String)

    @Query("SELECT COALESCE(SUM(bytes), 0) FROM downloads WHERE state = 'Done'")
    fun doneBytes(): Flow<Long>

    @Query("SELECT songId FROM downloads")
    suspend fun allIds(): List<String>

    @Query("UPDATE downloads SET bytes = :bytes, totalBytes = :total, state = :state WHERE songId = :id")
    suspend fun progress(id: String, bytes: Long, total: Long, state: DownloadState)
}

@Dao
interface LyricsDao {
    @Query("SELECT * FROM lyrics WHERE songId = :id")
    suspend fun get(id: String): LyricsEntity?

    @Upsert
    suspend fun put(lyrics: LyricsEntity)

    @Query("UPDATE lyrics SET offsetMs = :offset WHERE songId = :id")
    suspend fun setOffset(id: String, offset: Long)
}

@Dao
interface SearchDao {
    @Upsert
    suspend fun remember(search: SearchEntity)

    @Query("SELECT query FROM searches ORDER BY at DESC LIMIT 12")
    fun recent(): Flow<List<String>>

    @Query("DELETE FROM searches WHERE query = :query")
    suspend fun forget(query: String)

    @Query("DELETE FROM searches")
    suspend fun clear()
}

@Database(
    entities = [
        SongEntity::class, PlayEntity::class, PlaylistEntity::class, PlaylistSongEntity::class,
        SavedAlbumEntity::class, SavedArtistEntity::class, DownloadEntity::class, LyricsEntity::class, SearchEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class HidaraDb : RoomDatabase() {
    abstract fun songs(): SongDao
    abstract fun plays(): PlayDao
    abstract fun playlists(): PlaylistDao
    abstract fun saved(): SavedDao
    abstract fun downloads(): DownloadDao
    abstract fun lyrics(): LyricsDao
    abstract fun searches(): SearchDao

    companion object {
        fun open(context: Context): HidaraDb =
            Room.databaseBuilder(context, HidaraDb::class.java, "hidara.db").build()
    }
}
