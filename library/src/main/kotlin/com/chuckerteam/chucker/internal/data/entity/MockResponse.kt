package com.chuckerteam.chucker.internal.data.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "mock_responses")
internal data class MockResponse(
    @PrimaryKey(autoGenerate = true) var id: Long = 0,
    val name: String = "",
    val urlPattern: String = "",
    val method: String? = null,
    val statusCode: Int = 200,
    val responseBody: String? = null,
    val contentType: String = "application/json",
    val enabled: Boolean = true,
)
