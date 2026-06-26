package com.chuckerteam.chucker.internal.data.repository

import androidx.lifecycle.LiveData
import com.chuckerteam.chucker.internal.data.entity.MockResponse
import com.chuckerteam.chucker.internal.data.room.ChuckerDatabase

internal class MockResponseDatabaseRepository(database: ChuckerDatabase) : MockResponseRepository {
    private val dao = database.mockResponseDao()

    override fun getAll(): LiveData<List<MockResponse>> = dao.getAll()

    override fun getById(id: Long): LiveData<MockResponse?> = dao.getById(id)

    override fun findMatchingMock(url: String, method: String): MockResponse? =
        dao.getAllEnabled().firstOrNull { mock ->
            url.contains(mock.urlPattern, ignoreCase = true) &&
                (mock.method.isNullOrBlank() || mock.method.equals(method, ignoreCase = true))
        }

    override suspend fun insert(mock: MockResponse): Long? {
        val id = dao.insert(mock) ?: return null
        if (mock.enabled) disableConflicting(mock.urlPattern, mock.method, excludeId = id)
        return id
    }

    override suspend fun update(mock: MockResponse) {
        dao.update(mock)
        if (mock.enabled) disableConflicting(mock.urlPattern, mock.method, excludeId = mock.id)
    }

    override suspend fun delete(mock: MockResponse) {
        dao.delete(mock)
    }

    override suspend fun activateInGroup(mock: MockResponse) {
        if (mock.enabled) {
            dao.update(mock.copy(enabled = false))
        } else {
            dao.update(mock.copy(enabled = true))
            disableConflicting(mock.urlPattern, mock.method, excludeId = mock.id)
        }
    }

    private suspend fun disableConflicting(urlPattern: String, method: String?, excludeId: Long) {
        if (method.isNullOrBlank()) {
            dao.disableConflictingNullMethod(urlPattern, excludeId)
        } else {
            dao.disableConflictingWithMethod(urlPattern, method, excludeId)
        }
    }
}
