package com.chuckerteam.chucker.internal.ui.mock

import android.content.ContentResolver
import android.net.Uri
import androidx.lifecycle.LiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.chuckerteam.chucker.internal.data.entity.MockResponse
import com.chuckerteam.chucker.internal.data.repository.RepositoryProvider
import com.chuckerteam.chucker.internal.support.MockExporter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal class MockResponseViewModel : ViewModel() {
    val mocks: LiveData<List<MockResponse>> = RepositoryProvider.mockResponse().getAll()

    fun delete(mock: MockResponse) {
        viewModelScope.launch(Dispatchers.IO) {
            RepositoryProvider.mockResponse().delete(mock)
        }
    }

    fun toggleEnabled(mock: MockResponse) {
        viewModelScope.launch(Dispatchers.IO) {
            RepositoryProvider.mockResponse().update(mock.copy(enabled = !mock.enabled))
        }
    }

    fun activateInGroup(mock: MockResponse) {
        viewModelScope.launch(Dispatchers.IO) {
            RepositoryProvider.mockResponse().activateInGroup(mock)
        }
    }

    fun exportMocks(mocks: List<MockResponse>, uri: Uri, contentResolver: ContentResolver, onDone: (success: Boolean) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            val success = runCatching {
                val json = MockExporter.toJson(mocks)
                contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray()) }
            }.isSuccess
            withContext(Dispatchers.Main) { onDone(success) }
        }
    }

    fun importMocks(uri: Uri, contentResolver: ContentResolver, onDone: (count: Int) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            val count = runCatching {
                val json = contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) } ?: ""
                val mocks = MockExporter.fromJson(json)
                mocks.forEach { RepositoryProvider.mockResponse().insert(it) }
                mocks.size
            }.getOrDefault(-1)
            withContext(Dispatchers.Main) { onDone(count) }
        }
    }
}

internal class MockResponseEditViewModel(private val mockId: Long?) : ViewModel() {
    val mock: LiveData<MockResponse?> = if (mockId != null && mockId > 0L) {
        RepositoryProvider.mockResponse().getById(mockId)
    } else {
        androidx.lifecycle.MutableLiveData(null)
    }

    fun save(
        name: String,
        urlPattern: String,
        method: String?,
        statusCode: Int,
        responseBody: String?,
        contentType: String,
        currentId: Long,
    ) {
        val updated = MockResponse(
            id = currentId,
            name = name,
            urlPattern = urlPattern,
            method = method?.takeIf { it.isNotBlank() },
            statusCode = statusCode,
            responseBody = responseBody,
            contentType = contentType.takeIf { it.isNotBlank() } ?: "application/json",
            enabled = true,
        )
        viewModelScope.launch(Dispatchers.IO) {
            if (currentId == 0L) {
                RepositoryProvider.mockResponse().insert(updated)
            } else {
                RepositoryProvider.mockResponse().update(updated)
            }
        }
    }
}

internal class MockResponseEditViewModelFactory(
    private val mockId: Long?,
) : ViewModelProvider.NewInstanceFactory() {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        require(modelClass == MockResponseEditViewModel::class.java)
        @Suppress("UNCHECKED_CAST")
        return MockResponseEditViewModel(mockId) as T
    }
}
