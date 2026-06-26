package com.chuckerteam.chucker.internal.data.repository

import androidx.lifecycle.LiveData
import com.chuckerteam.chucker.internal.data.entity.MockResponse

internal interface MockResponseRepository {
    fun getAll(): LiveData<List<MockResponse>>
    fun getById(id: Long): LiveData<MockResponse?>
    fun findMatchingMock(url: String, method: String): MockResponse?
    suspend fun insert(mock: MockResponse): Long?
    suspend fun update(mock: MockResponse)
    suspend fun delete(mock: MockResponse)
    /** Enables [mock] and disables all other mocks in the same conflict group. */
    suspend fun activateInGroup(mock: MockResponse)
}
