package com.chuckerteam.chucker.internal.data.room

import androidx.lifecycle.LiveData
import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.chuckerteam.chucker.internal.data.entity.MockResponse

@Dao
internal interface MockResponseDao {
    @Query("SELECT * FROM mock_responses ORDER BY id DESC")
    fun getAll(): LiveData<List<MockResponse>>

    @Query("SELECT * FROM mock_responses WHERE enabled = 1")
    fun getAllEnabled(): List<MockResponse>

    @Insert
    suspend fun insert(mock: MockResponse): Long?

    @Update
    suspend fun update(mock: MockResponse): Int

    @Delete
    suspend fun delete(mock: MockResponse)

    @Query("SELECT * FROM mock_responses WHERE id = :id")
    fun getById(id: Long): LiveData<MockResponse?>

    /** Disables all enabled mocks with the same urlPattern and a null method, except [excludeId]. */
    @Query("UPDATE mock_responses SET enabled = 0 WHERE urlPattern = :urlPattern AND id != :excludeId AND method IS NULL")
    suspend fun disableConflictingNullMethod(urlPattern: String, excludeId: Long)

    /** Disables all enabled mocks with the same urlPattern and matching method, except [excludeId]. */
    @Query("UPDATE mock_responses SET enabled = 0 WHERE urlPattern = :urlPattern AND id != :excludeId AND method = :method COLLATE NOCASE")
    suspend fun disableConflictingWithMethod(urlPattern: String, method: String, excludeId: Long)
}
