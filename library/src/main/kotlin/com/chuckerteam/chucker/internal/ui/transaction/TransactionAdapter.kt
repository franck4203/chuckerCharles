package com.chuckerteam.chucker.internal.ui.transaction

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.core.widget.ImageViewCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.chuckerteam.chucker.R
import com.chuckerteam.chucker.databinding.ChuckerListItemTransactionBinding
import com.chuckerteam.chucker.databinding.ChuckerListItemTransactionGroupBinding
import com.chuckerteam.chucker.internal.data.entity.HttpTransaction
import com.chuckerteam.chucker.internal.data.entity.HttpTransactionTuple
import java.text.DateFormat
import javax.net.ssl.HttpsURLConnection

internal class TransactionAdapter internal constructor(
    context: Context,
    private val onTransactionClick: (Long) -> Unit,
    private val onTransactionLongClick: (Long) -> Unit,
    private val onGroupClick: (String) -> Unit,
) : ListAdapter<TransactionListItem, RecyclerView.ViewHolder>(TransactionListItemDiffCallback) {

    private var isSelectionMode = false
    private val selectedTransactionIds = mutableSetOf<Long>()
    private val colorDefault: Int = ContextCompat.getColor(context, R.color.chucker_status_default)
    private val colorRequested: Int = ContextCompat.getColor(context, R.color.chucker_status_requested)
    private val colorError: Int = ContextCompat.getColor(context, R.color.chucker_status_error)
    private val color500: Int = ContextCompat.getColor(context, R.color.chucker_status_500)
    private val color400: Int = ContextCompat.getColor(context, R.color.chucker_status_400)
    private val color300: Int = ContextCompat.getColor(context, R.color.chucker_status_300)
    private val colorSelected = ContextCompat.getColor(context, R.color.chucker_status_multiple_selection)
    private val backgroundSelectableAttr =
        TypedValue().also {
            context.theme.resolveAttribute(android.R.attr.selectableItemBackground, it, true)
        }

    companion object {
        private const val VIEW_TYPE_GROUP = 0
        private const val VIEW_TYPE_TRANSACTION = 1
    }

    override fun getItemViewType(position: Int): Int =
        when (getItem(position)) {
            is TransactionListItem.GroupHeader -> VIEW_TYPE_GROUP
            is TransactionListItem.TransactionItem -> VIEW_TYPE_TRANSACTION
        }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder =
        when (viewType) {
            VIEW_TYPE_GROUP -> GroupHeaderViewHolder(
                ChuckerListItemTransactionGroupBinding.inflate(
                    LayoutInflater.from(parent.context), parent, false,
                ),
            )
            else -> TransactionViewHolder(
                ChuckerListItemTransactionBinding.inflate(
                    LayoutInflater.from(parent.context), parent, false,
                ),
            )
        }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val item = getItem(position)) {
            is TransactionListItem.GroupHeader -> (holder as GroupHeaderViewHolder).bind(item)
            is TransactionListItem.TransactionItem -> (holder as TransactionViewHolder).bind(item.transaction)
        }
    }

    internal fun setSelectionMode(enabled: Boolean) {
        isSelectionMode = enabled
    }

    internal fun clearSelections() {
        val previouslySelectedIds = selectedTransactionIds.toSet()
        selectedTransactionIds.clear()
        previouslySelectedIds.forEach { id ->
            val position = currentList.indexOfFirst { item ->
                item is TransactionListItem.TransactionItem && item.transaction.id == id
            }
            if (position != -1) notifyItemChanged(position)
        }
    }

    @SuppressLint("NotifyDataSetChanged")
    internal fun setSelectedTransactionIds(ids: List<Long>) {
        selectedTransactionIds.clear()
        selectedTransactionIds.addAll(ids)
        notifyDataSetChanged()
    }

    inner class GroupHeaderViewHolder(
        private val binding: ChuckerListItemTransactionGroupBinding,
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(header: TransactionListItem.GroupHeader) {
            binding.host.text = header.host.ifEmpty { "unknown" }
            binding.count.text = header.count.toString()
            binding.arrow.rotation = if (header.isExpanded) 180f else 0f
            itemView.setOnClickListener { onGroupClick(header.host) }
        }
    }

    inner class TransactionViewHolder(
        private val itemBinding: ChuckerListItemTransactionBinding,
    ) : RecyclerView.ViewHolder(itemBinding.root) {
        private var transactionId: Long? = null

        init {
            itemView.setOnClickListener {
                val id = transactionId ?: return@setOnClickListener
                if (isSelectionMode) {
                    onTransactionLongClick(id)
                    toggleSelection(id)
                } else {
                    onTransactionClick(id)
                }
            }

            itemView.setOnLongClickListener {
                val id = transactionId ?: return@setOnLongClickListener false
                onTransactionLongClick(id)
                toggleSelection(id)
                true
            }
        }

        @SuppressLint("SetTextI18n")
        fun bind(transaction: HttpTransactionTuple) {
            transactionId = transaction.id
            updateSelectionState(transaction.id)

            itemBinding.apply {
                displayGraphQlFields(transaction.graphQlOperationName, transaction.graphQlDetected)
                path.text = "${transaction.method} ${transaction.getFormattedPath(encode = false)}"
                host.text = transaction.host
                timeStart.text = DateFormat.getTimeInstance().format(transaction.requestDate)

                setProtocolImage(if (transaction.isSsl) ProtocolResources.Https() else ProtocolResources.Http())

                mockBadge.isVisible = transaction.isMocked

                if (transaction.status == HttpTransaction.Status.Complete) {
                    code.text = transaction.responseCode.toString()
                    duration.text = transaction.durationString
                    size.text = transaction.totalSizeString
                } else {
                    code.text = ""
                    duration.text = ""
                    size.text = ""
                }

                if (transaction.status == HttpTransaction.Status.Failed) {
                    code.text = "!!!"
                }
            }

            setStatusColor(transaction)
        }

        private fun toggleSelection(id: Long) {
            if (selectedTransactionIds.contains(id)) {
                selectedTransactionIds.remove(id)
            } else {
                selectedTransactionIds.add(id)
            }
            notifyItemChanged(adapterPosition)
        }

        private fun updateSelectionState(transactionId: Long) {
            if (selectedTransactionIds.contains(transactionId)) {
                itemView.setBackgroundColor(colorSelected)
            } else {
                itemView.setBackgroundResource(backgroundSelectableAttr.resourceId)
            }
        }

        private fun setProtocolImage(resources: ProtocolResources) {
            itemBinding.ssl.setImageDrawable(
                AppCompatResources.getDrawable(itemView.context, resources.icon),
            )
            ImageViewCompat.setImageTintList(
                itemBinding.ssl,
                ColorStateList.valueOf(ContextCompat.getColor(itemView.context, resources.color)),
            )
        }

        private fun setStatusColor(transaction: HttpTransactionTuple) {
            val color: Int =
                when {
                    (transaction.status === HttpTransaction.Status.Failed) -> colorError
                    (transaction.status === HttpTransaction.Status.Requested) -> colorRequested
                    (transaction.responseCode == null) -> colorDefault
                    (transaction.responseCode!! >= HttpsURLConnection.HTTP_INTERNAL_ERROR) -> color500
                    (transaction.responseCode!! >= HttpsURLConnection.HTTP_BAD_REQUEST) -> color400
                    (transaction.responseCode!! >= HttpsURLConnection.HTTP_MULT_CHOICE) -> color300
                    else -> colorDefault
                }
            itemBinding.code.setTextColor(color)
            itemBinding.path.setTextColor(color)
        }
    }
}

private fun ChuckerListItemTransactionBinding.displayGraphQlFields(
    graphQlOperationName: String?,
    graphQLDetected: Boolean,
) {
    graphqlIcon.isVisible = graphQLDetected
    graphqlPath.isVisible = graphQLDetected

    if (graphQLDetected) {
        graphqlPath.text = graphQlOperationName
            ?: root.resources.getString(R.string.chucker_graphql_operation_is_empty)
    }
}

private object TransactionListItemDiffCallback : DiffUtil.ItemCallback<TransactionListItem>() {
    override fun areItemsTheSame(oldItem: TransactionListItem, newItem: TransactionListItem): Boolean =
        when {
            oldItem is TransactionListItem.GroupHeader && newItem is TransactionListItem.GroupHeader ->
                oldItem.host == newItem.host
            oldItem is TransactionListItem.TransactionItem && newItem is TransactionListItem.TransactionItem ->
                oldItem.transaction.id == newItem.transaction.id
            else -> false
        }

    override fun areContentsTheSame(oldItem: TransactionListItem, newItem: TransactionListItem): Boolean =
        oldItem == newItem

    override fun getChangePayload(oldItem: TransactionListItem, newItem: TransactionListItem) = Unit
}
