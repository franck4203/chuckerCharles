package com.chuckerteam.chucker.internal.ui.mock

import com.chuckerteam.chucker.internal.data.entity.MockResponse

internal sealed class MockListItem {
    data class Single(val mock: MockResponse) : MockListItem()

    data class GroupHeader(
        val urlPattern: String,
        val method: String?,
        val mockCount: Int,
        val activeName: String,
        val isExpanded: Boolean,
        val groupKey: String,
    ) : MockListItem()

    data class GroupChild(val mock: MockResponse) : MockListItem()
}

/** Key identifying a conflict group: mocks with the same key would match the same requests. */
internal fun conflictKey(mock: MockResponse): String {
    val m = mock.method?.trim()?.uppercase()?.takeIf { it.isNotBlank() } ?: "*"
    return "${mock.urlPattern}|$m"
}
