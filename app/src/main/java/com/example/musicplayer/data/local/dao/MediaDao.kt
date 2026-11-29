package com.example.musicplayer.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.musicplayer.data.local.entity.MediaItemEntity
import kotlinx.coroutines.flow.Flow

/** Database access for the scanned local media library. */
@Dao
interface MediaDao {
    @Query("SELECT * FROM media_items")
    suspend fun getAll(): List<MediaItemEntity>

    @Query("SELECT * FROM media_items ORDER BY title COLLATE NOCASE")
    fun observeAll(): Flow<List<MediaItemEntity>>

    @Query("SELECT * FROM media_items WHERE folder_path = :folderPath ORDER BY title COLLATE NOCASE")
    fun observeByFolder(folderPath: String): Flow<List<MediaItemEntity>>

    @Query("SELECT DISTINCT folder_path FROM media_items ORDER BY folder_path COLLATE NOCASE")
    fun observeFolders(): Flow<List<String>>

    @Query(
        "SELECT * FROM media_items WHERE title LIKE '%' || :query || '%' " +
            "OR artist LIKE '%' || :query || '%' OR album LIKE '%' || :query || '%' " +
            "ORDER BY title COLLATE NOCASE",
    )
    fun search(query: String): Flow<List<MediaItemEntity>>

    @Query("SELECT * FROM media_items WHERE file_path = :filePath LIMIT 1")
    suspend fun findByPath(filePath: String): MediaItemEntity?

    @Query("SELECT file_path FROM media_items")
    suspend fun getAllPaths(): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: MediaItemEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<MediaItemEntity>)

    @Update
    suspend fun update(item: MediaItemEntity)

    @Delete
    suspend fun delete(item: MediaItemEntity)

    @Query("DELETE FROM media_items WHERE file_path IN (:paths)")
    suspend fun deleteByPaths(paths: List<String>)
}
