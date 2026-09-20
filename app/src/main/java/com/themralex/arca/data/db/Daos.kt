package com.themralex.arca.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import com.themralex.arca.data.parse.FolderKind
import kotlinx.coroutines.flow.Flow

/** Película con los datos técnicos de su archivo y el progreso del perfil. */
data class MovieRow(
    val id: Long,
    val title: String,
    val year: Int?,
    val plot: String?,
    val genres: String?,
    val posterUri: String?,
    val fanartUri: String?,
    val addedAt: Long,
    val folderId: Long,
    val parentDocId: String,
    val thumbPath: String?,
    val fileName: String,
    val relPath: String,
    val size: Long,
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val hdr: String?,
    val videoCodec: String?,
    val audioTracks: String?,
    val subtitleTracks: String?,
    val posMs: Long?,
    val progDurMs: Long?,
    val watched: Boolean?,
    val lastPlayed: Long?,
)

data class EpisodeRow(
    val id: Long,
    val showId: Long,
    val season: Int,
    val number: Int,
    val numberEnd: Int?,
    val title: String?,
    val addedAt: Long,
    val folderId: Long,
    val thumbPath: String?,
    val fileName: String,
    val size: Long,
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val hdr: String?,
    val videoCodec: String?,
    val audioTracks: String?,
    val subtitleTracks: String?,
    val posMs: Long?,
    val progDurMs: Long?,
    val watched: Boolean?,
    val lastPlayed: Long?,
)

data class FolderStats(
    val folderId: Long,
    val files: Int,
    val totalSize: Long,
    val doubtful: Int,
    val unidentified: Int,
    val duplicates: Int,
)

@Dao
interface FolderDao {
    @Query("SELECT * FROM folders ORDER BY addedAt")
    fun all(): Flow<List<FolderEntity>>

    @Query("SELECT * FROM folders ORDER BY addedAt")
    suspend fun allNow(): List<FolderEntity>

    @Query("SELECT * FROM folders WHERE id = :id")
    suspend fun get(id: Long): FolderEntity?

    @Query("SELECT * FROM folders WHERE treeUri = :uri")
    suspend fun byUri(uri: String): FolderEntity?

    @Insert
    suspend fun insert(f: FolderEntity): Long

    @Update
    suspend fun update(f: FolderEntity)

    @Query("UPDATE folders SET kind = :kind WHERE id = :id")
    suspend fun setKind(id: Long, kind: FolderKind)

    @Query("UPDATE folders SET lastScan = :at, unavailable = :unavailable WHERE id = :id")
    suspend fun setScanned(id: Long, at: Long, unavailable: Boolean)

    @Query("DELETE FROM folders WHERE id = :id")
    suspend fun delete(id: Long)

    @Query(
        """SELECT folderId, COUNT(*) AS files, COALESCE(SUM(size),0) AS totalSize,
           SUM(CASE WHEN status = 'DOUBTFUL' AND hidden = 0 THEN 1 ELSE 0 END) AS doubtful,
           SUM(CASE WHEN status = 'UNIDENTIFIED' AND hidden = 0 THEN 1 ELSE 0 END) AS unidentified,
           SUM(CASE WHEN status = 'DUPLICATE' THEN 1 ELSE 0 END) AS duplicates
           FROM files WHERE kind != 'SUBTITLE' GROUP BY folderId"""
    )
    fun stats(): Flow<List<FolderStats>>
}

@Dao
interface FileDao {
    @Query("SELECT * FROM files WHERE folderId = :folderId")
    suspend fun inFolder(folderId: Long): List<FileEntity>

    @Query("SELECT * FROM files WHERE folderId = :folderId ORDER BY relPath COLLATE NOCASE")
    fun inFolderFlow(folderId: Long): Flow<List<FileEntity>>

    @Query("SELECT * FROM files WHERE id = :id")
    suspend fun get(id: Long): FileEntity?

    @Query("SELECT * FROM files WHERE id = :id")
    fun flow(id: Long): Flow<FileEntity?>

    @Query("SELECT * FROM files WHERE id IN (:ids)")
    suspend fun getMany(ids: List<Long>): List<FileEntity>

    @Query("SELECT * FROM files WHERE subtitleOf = :videoId")
    suspend fun subtitlesOf(videoId: Long): List<FileEntity>

    @Query("SELECT * FROM files WHERE subtitleOf = :videoId")
    fun subtitlesFlow(videoId: Long): Flow<List<FileEntity>>

    @Query(
        """SELECT * FROM files WHERE status IN ('DOUBTFUL','UNIDENTIFIED') AND hidden = 0
           AND (:folderId IS NULL OR folderId = :folderId)
           ORDER BY confidence DESC, relPath COLLATE NOCASE"""
    )
    fun review(folderId: Long?): Flow<List<FileEntity>>

    @Query("SELECT COUNT(*) FROM files WHERE status IN ('DOUBTFUL','UNIDENTIFIED') AND hidden = 0")
    fun reviewCount(): Flow<Int>

    @Query("SELECT * FROM files WHERE kind NOT IN ('SUBTITLE','IGNORED') AND hidden = 0")
    fun videos(): Flow<List<FileEntity>>

    @Query("SELECT * FROM files WHERE kind NOT IN ('SUBTITLE','IGNORED') AND probed = 0 AND status != 'IGNORED'")
    suspend fun unprobed(): List<FileEntity>

    @Query("SELECT * FROM files WHERE kind NOT IN ('SUBTITLE','IGNORED') AND thumbPath IS NULL AND probed = 1")
    suspend fun withoutThumb(): List<FileEntity>

    @Insert
    suspend fun insertAll(files: List<FileEntity>): List<Long>

    @Update
    suspend fun updateAll(files: List<FileEntity>)

    @Update
    suspend fun update(file: FileEntity)

    @Query("DELETE FROM files WHERE id IN (:ids)")
    suspend fun deleteIds(ids: List<Long>)

    @Query("DELETE FROM files WHERE folderId = :folderId")
    suspend fun deleteFolder(folderId: Long)

    @Query("UPDATE files SET thumbPath = NULL")
    suspend fun clearThumbs()

    @Query("SELECT * FROM files WHERE name = :name AND size = :size LIMIT 1")
    suspend fun byNameAndSize(name: String, size: Long): FileEntity?

    @Query("SELECT * FROM files WHERE name = :name LIMIT 1")
    suspend fun byName(name: String): FileEntity?
}

@Dao
interface LibraryDao {
    @Query(
        """SELECT m.id, m.title, m.year, m.plot, m.genres, m.posterUri, m.fanartUri, m.addedAt, m.folderId, m.parentDocId,
           f.thumbPath, f.name AS fileName, f.relPath, f.size, f.durationMs, f.width, f.height, f.hdr, f.videoCodec,
           f.audioTracks, f.subtitleTracks,
           p.positionMs AS posMs, p.durationMs AS progDurMs, p.watched AS watched, p.updatedAt AS lastPlayed
           FROM movies m JOIN files f ON f.id = m.id
           LEFT JOIN progress p ON p.fileId = m.id AND p.profileId = :profileId"""
    )
    fun movies(profileId: Long): Flow<List<MovieRow>>

    @Query(
        """SELECT e.id, e.showId, e.season, e.number, e.numberEnd, e.title, e.addedAt, f.folderId,
           f.thumbPath, f.name AS fileName, f.size, f.durationMs, f.width, f.height, f.hdr, f.videoCodec,
           f.audioTracks, f.subtitleTracks,
           p.positionMs AS posMs, p.durationMs AS progDurMs, p.watched AS watched, p.updatedAt AS lastPlayed
           FROM episodes e JOIN files f ON f.id = e.id
           LEFT JOIN progress p ON p.fileId = e.id AND p.profileId = :profileId"""
    )
    fun episodes(profileId: Long): Flow<List<EpisodeRow>>

    @Query("SELECT * FROM shows")
    fun shows(): Flow<List<ShowEntity>>

    @Query("SELECT * FROM movies")
    suspend fun allMovies(): List<MovieEntity>

    @Query("SELECT * FROM episodes")
    suspend fun allEpisodes(): List<EpisodeEntity>

    @Query("SELECT * FROM shows")
    suspend fun allShows(): List<ShowEntity>

    @Upsert
    suspend fun upsertMovies(m: List<MovieEntity>)

    @Upsert
    suspend fun upsertEpisodes(e: List<EpisodeEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertShow(s: ShowEntity): Long

    @Update
    suspend fun updateShow(s: ShowEntity)

    @Query("SELECT * FROM shows WHERE titleKey = :key")
    suspend fun showByKey(key: String): ShowEntity?

    @Query("DELETE FROM movies WHERE id IN (:ids)")
    suspend fun deleteMovies(ids: List<Long>)

    @Query("DELETE FROM episodes WHERE id IN (:ids)")
    suspend fun deleteEpisodes(ids: List<Long>)

    @Query("DELETE FROM shows WHERE id NOT IN (SELECT DISTINCT showId FROM episodes)")
    suspend fun deleteEmptyShows()
}

@Dao
interface ProgressDao {
    @Query("SELECT * FROM progress WHERE profileId = :profileId AND fileId = :fileId")
    suspend fun get(profileId: Long, fileId: Long): ProgressEntity?

    @Query("SELECT * FROM progress WHERE profileId = :profileId AND fileId = :fileId")
    fun flow(profileId: Long, fileId: Long): Flow<ProgressEntity?>

    @Query("SELECT * FROM progress WHERE profileId = :profileId")
    suspend fun forProfile(profileId: Long): List<ProgressEntity>

    @Upsert
    suspend fun upsert(p: ProgressEntity)

    @Upsert
    suspend fun upsertAll(p: List<ProgressEntity>)

    @Query("DELETE FROM progress WHERE profileId = :profileId AND fileId = :fileId")
    suspend fun delete(profileId: Long, fileId: Long)

    @Query("SELECT COUNT(*) FROM progress WHERE profileId = :profileId AND watched = 1")
    fun watchedCount(profileId: Long): Flow<Int>

    @Query("SELECT COUNT(*) FROM progress WHERE profileId = :profileId AND watched = 0 AND positionMs > 0")
    fun inProgressCount(profileId: Long): Flow<Int>
}

@Dao
interface ProfileDao {
    @Query("SELECT * FROM profiles ORDER BY id")
    fun all(): Flow<List<ProfileEntity>>

    @Query("SELECT * FROM profiles ORDER BY id")
    suspend fun allNow(): List<ProfileEntity>

    @Query("SELECT * FROM profiles WHERE id = :id")
    suspend fun get(id: Long): ProfileEntity?

    @Insert
    suspend fun insert(p: ProfileEntity): Long

    @Update
    suspend fun update(p: ProfileEntity)

    @Query("DELETE FROM profiles WHERE id = :id")
    suspend fun delete(id: Long)
}

@Dao
interface RuleDao {
    @Query("SELECT * FROM folder_rules WHERE folderId = :folderId")
    suspend fun forFolder(folderId: Long): List<FolderRuleEntity>

    /** REPLACE: el conflicto es por (carpeta, patrón), así que la regla nueva sustituye a la vieja. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(r: FolderRuleEntity)

    @Query("DELETE FROM folder_rules WHERE folderId = :folderId")
    suspend fun deleteFolder(folderId: Long)
}

@Dao
interface SearchDao {
    @Query("SELECT * FROM search_history ORDER BY at DESC LIMIT 8")
    fun recent(): Flow<List<SearchHistoryEntity>>

    @Upsert
    suspend fun add(e: SearchHistoryEntity)

    @Query("DELETE FROM search_history")
    suspend fun clear()
}

@Dao
interface MetaDao {
    @Query("SELECT * FROM meta")
    fun all(): Flow<List<MetaEntity>>

    @Query("SELECT * FROM meta WHERE `key` = :key")
    suspend fun get(key: String): MetaEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(rows: List<MetaEntity>)

    @Query("DELETE FROM meta")
    suspend fun deleteAll()

    @Query("DELETE FROM meta WHERE `key` = :key OR `key` LIKE :prefix")
    suspend fun deleteWithPrefix(key: String, prefix: String)
}

