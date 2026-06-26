package com.chuckerteam.chucker.internal.ui.transaction

import com.chuckerteam.chucker.internal.data.entity.HttpTransactionTuple

internal sealed class TransactionListItem {
    data class GroupHeader(
        val host: String,
        val count: Int,
        val isExpanded: Boolean,
    ) : TransactionListItem()

    data class TransactionItem(
        val transaction: HttpTransactionTuple,
    ) : TransactionListItem()
}
