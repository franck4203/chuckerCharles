package com.chuckerteam.chucker.internal.support

import com.chuckerteam.chucker.internal.data.entity.MockResponse
import org.json.JSONArray
import org.json.JSONObject

internal object MockExporter {

    fun toJson(mocks: List<MockResponse>): String {
        val arr = JSONArray()
        mocks.forEach { mock ->
            arr.put(JSONObject().apply {
                put("name", mock.name)
                put("urlPattern", mock.urlPattern)
                mock.method?.let { put("method", it) }
                put("statusCode", mock.statusCode)
                mock.responseBody?.let { put("responseBody", it) }
                put("contentType", mock.contentType)
                put("enabled", mock.enabled)
            })
        }
        return arr.toString(2)
    }

    /** Returns the parsed mocks (id = 0 so Room will auto-generate), or empty list on error. */
    fun fromJson(json: String): List<MockResponse> =
        runCatching {
            val arr = JSONArray(json)
            (0 until arr.length()).map { i ->
                val obj = arr.getJSONObject(i)
                MockResponse(
                    id = 0,
                    name = obj.optString("name", ""),
                    urlPattern = obj.optString("urlPattern", ""),
                    method = obj.optString("method", "").takeIf { it.isNotBlank() },
                    statusCode = obj.optInt("statusCode", 200),
                    responseBody = obj.optString("responseBody", "").takeIf { it.isNotBlank() },
                    contentType = obj.optString("contentType", "application/json"),
                    enabled = obj.optBoolean("enabled", true),
                )
            }
        }.getOrDefault(emptyList())
}
