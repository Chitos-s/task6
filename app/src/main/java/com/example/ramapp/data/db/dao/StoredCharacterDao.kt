package com.example.ramapp.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.ramapp.data.db.entity.StoredCharacterEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface StoredCharacterDao {
    
    @Query("SELECT * FROM stored_characters WHERE filterHash = :filterHash ORDER BY storedAt DESC")
    suspend fun getStoredCharacters(filterHash: String): List<StoredCharacterEntity>
    
    @Query("SELECT * FROM stored_characters WHERE filterHash = :filterHash AND page = :page ORDER BY id ASC")
    suspend fun getCharactersForPage(filterHash: String, page: Int): List<StoredCharacterEntity>

    @Query("SELECT * FROM stored_characters WHERE filterHash = :filterHash AND page = :page ORDER BY id ASC")
    fun observeCharactersForPage(filterHash: String, page: Int): Flow<List<StoredCharacterEntity>>

    @Query("SELECT * FROM stored_characters WHERE filterHash = :filterHash ORDER BY storedAt DESC")
    fun observeStoredCharacters(filterHash: String): Flow<List<StoredCharacterEntity>>

    @Query("SELECT * FROM stored_characters ORDER BY storedAt DESC")
    fun observeAllStoredCharacters(): Flow<List<StoredCharacterEntity>>

    @Query("SELECT * FROM stored_characters ORDER BY storedAt DESC")
    suspend fun getAllStoredCharacters(): List<StoredCharacterEntity>

    @Query(
        """
        SELECT sc.* FROM stored_characters sc
        INNER JOIN (
            SELECT id, MAX(rowid) AS latestRowId
            FROM stored_characters
            WHERE storedAt >= :expirationTime
            GROUP BY id
        ) latest ON latest.id = sc.id AND latest.latestRowId = sc.rowid
        WHERE (:status IS NULL OR LOWER(sc.status) = LOWER(:status))
          AND (:gender IS NULL OR LOWER(sc.gender) = LOWER(:gender))
          AND (:nameQuery IS NULL OR LOWER(sc.name) LIKE '%' || LOWER(:nameQuery) || '%')
          AND (:speciesQuery IS NULL OR LOWER(sc.species) LIKE '%' || LOWER(:speciesQuery) || '%')
          AND (:typeQuery IS NULL OR LOWER(sc.type) LIKE '%' || LOWER(:typeQuery) || '%')
        ORDER BY sc.id ASC
        LIMIT :limit OFFSET :offset
        """
    )
    fun observeLatestFilteredCharactersPage(
        expirationTime: Long,
        status: String?,
        gender: String?,
        nameQuery: String?,
        speciesQuery: String?,
        typeQuery: String?,
        limit: Int,
        offset: Int
    ): Flow<List<StoredCharacterEntity>>

    @Query(
        """
        SELECT COUNT(*) FROM (
            SELECT sc.id FROM stored_characters sc
            INNER JOIN (
                SELECT id, MAX(rowid) AS latestRowId
                FROM stored_characters
                WHERE storedAt >= :expirationTime
                GROUP BY id
            ) latest ON latest.id = sc.id AND latest.latestRowId = sc.rowid
            WHERE (:status IS NULL OR LOWER(sc.status) = LOWER(:status))
              AND (:gender IS NULL OR LOWER(sc.gender) = LOWER(:gender))
              AND (:nameQuery IS NULL OR LOWER(sc.name) LIKE '%' || LOWER(:nameQuery) || '%')
              AND (:speciesQuery IS NULL OR LOWER(sc.species) LIKE '%' || LOWER(:speciesQuery) || '%')
              AND (:typeQuery IS NULL OR LOWER(sc.type) LIKE '%' || LOWER(:typeQuery) || '%')
            GROUP BY sc.id
        )
        """
    )
    fun observeLatestFilteredCharacterCount(
        expirationTime: Long,
        status: String?,
        gender: String?,
        nameQuery: String?,
        speciesQuery: String?,
        typeQuery: String?
    ): Flow<Int>

    @Query("SELECT COALESCE(MAX(page), 0) FROM stored_characters WHERE filterHash = :filterHash")
    suspend fun getMaxStoredPage(filterHash: String): Int
    
    @Query("SELECT * FROM stored_characters WHERE filterHash = :filterHash AND id = :id")
    suspend fun getStoredCharacter(filterHash: String, id: Int): StoredCharacterEntity?

    @Query("SELECT * FROM stored_characters WHERE id = :id ORDER BY storedAt DESC LIMIT 1")
    suspend fun getStoredCharacterById(id: Int): StoredCharacterEntity?
    
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveCharacter(character: StoredCharacterEntity)
    
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveCharacters(characters: List<StoredCharacterEntity>)
    
    @Query("DELETE FROM stored_characters WHERE storedAt < :expirationTime")
    suspend fun clearExpiredData(expirationTime: Long)
    
    @Query("DELETE FROM stored_characters WHERE filterHash = :filterHash")
    suspend fun clearDataByFilter(filterHash: String)

    @Query("DELETE FROM stored_characters")
    suspend fun clearAllData()
}
