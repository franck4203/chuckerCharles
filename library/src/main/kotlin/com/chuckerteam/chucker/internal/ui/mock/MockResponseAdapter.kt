package com.chuckerteam.chucker.internal.ui.mock

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.chuckerteam.chucker.databinding.ChuckerListItemMockBinding
import com.chuckerteam.chucker.databinding.ChuckerListItemMockChildBinding
import com.chuckerteam.chucker.databinding.ChuckerListItemMockGroupHeaderBinding
import com.chuckerteam.chucker.internal.data.entity.MockResponse

internal class MockResponseAdapter(
    private val onEdit: (MockResponse) -> Unit,
    private val onDelete: (MockResponse) -> Unit,
    private val onToggle: (MockResponse) -> Unit,
    private val onActivate: (MockResponse) -> Unit,
) : ListAdapter<MockListItem, RecyclerView.ViewHolder>(DIFF_CALLBACK) {

    private var rawMocks: List<MockResponse> = emptyList()
    private val knownGroupKeys = mutableSetOf<String>()
    private val expandedGroups = mutableSetOf<String>()

    fun submitMocks(mocks: List<MockResponse>) {
        rawMocks = mocks
        mocks.groupBy { conflictKey(it) }
            .filter { (_, v) -> v.size > 1 }
            .keys
            .forEach { key -> if (knownGroupKeys.add(key)) expandedGroups.add(key) }
        rebuildAndSubmit()
    }

    private fun rebuildAndSubmit() {
        val newList = buildList {
            rawMocks.groupBy { conflictKey(it) }.values.forEach { mocks ->
                if (mocks.size == 1) {
                    add(MockListItem.Single(mocks[0]))
                } else {
                    val key = conflictKey(mocks[0])
                    val isExpanded = key in expandedGroups
                    val activeName = mocks.find { it.enabled }
                        ?.let { it.name.takeIf { n -> n.isNotBlank() } ?: it.urlPattern }
                        ?: ""
                    add(MockListItem.GroupHeader(
                        urlPattern = mocks[0].urlPattern,
                        method = mocks[0].method,
                        mockCount = mocks.size,
                        activeName = activeName,
                        isExpanded = isExpanded,
                        groupKey = key,
                    ))
                    if (isExpanded) mocks.forEach { add(MockListItem.GroupChild(it)) }
                }
            }
        }
        submitList(newList)
    }

    private fun toggleGroup(key: String) {
        if (key in expandedGroups) expandedGroups.remove(key) else expandedGroups.add(key)
        rebuildAndSubmit()
    }

    override fun getItemViewType(position: Int): Int = when (getItem(position)) {
        is MockListItem.Single -> VIEW_TYPE_SINGLE
        is MockListItem.GroupHeader -> VIEW_TYPE_GROUP_HEADER
        is MockListItem.GroupChild -> VIEW_TYPE_GROUP_CHILD
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder =
        when (viewType) {
            VIEW_TYPE_GROUP_HEADER -> GroupHeaderViewHolder(
                ChuckerListItemMockGroupHeaderBinding.inflate(LayoutInflater.from(parent.context), parent, false)
            )
            VIEW_TYPE_GROUP_CHILD -> GroupChildViewHolder(
                ChuckerListItemMockChildBinding.inflate(LayoutInflater.from(parent.context), parent, false)
            )
            else -> SingleViewHolder(
                ChuckerListItemMockBinding.inflate(LayoutInflater.from(parent.context), parent, false)
            )
        }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val item = getItem(position)) {
            is MockListItem.Single -> (holder as SingleViewHolder).bind(item.mock)
            is MockListItem.GroupHeader -> (holder as GroupHeaderViewHolder).bind(item)
            is MockListItem.GroupChild -> (holder as GroupChildViewHolder).bind(item.mock)
        }
    }

    inner class SingleViewHolder(private val b: ChuckerListItemMockBinding) : RecyclerView.ViewHolder(b.root) {
        fun bind(mock: MockResponse) {
            b.mockName.text = mock.name.ifBlank { "" }
            b.mockName.isVisible = mock.name.isNotBlank()
            b.mockUrlPattern.text = mock.urlPattern
            b.mockStatusCode.text = mock.statusCode.toString()
            b.mockMethod.text = mock.method?.uppercase() ?: "*"
            b.mockEnabled.isChecked = mock.enabled
            b.root.setOnClickListener { onEdit(mock) }
            b.mockEnabled.setOnClickListener { onToggle(mock) }
            b.mockDelete.setOnClickListener { onDelete(mock) }
        }
    }

    inner class GroupHeaderViewHolder(private val b: ChuckerListItemMockGroupHeaderBinding) : RecyclerView.ViewHolder(b.root) {
        fun bind(header: MockListItem.GroupHeader) {
            b.groupMethod.text = header.method?.uppercase() ?: "*"
            b.groupUrlPattern.text = header.urlPattern
            b.groupCount.text = b.root.context.getString(
                com.chuckerteam.chucker.R.string.chucker_mock_group_count, header.mockCount
            )
            b.groupActiveName.text = header.activeName
            b.groupArrow.rotation = if (header.isExpanded) 180f else 0f
            b.root.setOnClickListener { toggleGroup(header.groupKey) }
        }
    }

    inner class GroupChildViewHolder(private val b: ChuckerListItemMockChildBinding) : RecyclerView.ViewHolder(b.root) {
        fun bind(mock: MockResponse) {
            b.childName.text = mock.name.ifBlank { mock.urlPattern }
            b.childStatusCode.text = mock.statusCode.toString()
            b.childRadio.isChecked = mock.enabled
            b.root.setOnClickListener { onActivate(mock) }
            b.childEdit.setOnClickListener { onEdit(mock) }
            b.childDelete.setOnClickListener { onDelete(mock) }
        }
    }

    companion object {
        private const val VIEW_TYPE_SINGLE = 0
        private const val VIEW_TYPE_GROUP_HEADER = 1
        private const val VIEW_TYPE_GROUP_CHILD = 2

        private val DIFF_CALLBACK = object : DiffUtil.ItemCallback<MockListItem>() {
            override fun areItemsTheSame(oldItem: MockListItem, newItem: MockListItem): Boolean =
                when {
                    oldItem is MockListItem.Single && newItem is MockListItem.Single ->
                        oldItem.mock.id == newItem.mock.id
                    oldItem is MockListItem.GroupHeader && newItem is MockListItem.GroupHeader ->
                        oldItem.groupKey == newItem.groupKey
                    oldItem is MockListItem.GroupChild && newItem is MockListItem.GroupChild ->
                        oldItem.mock.id == newItem.mock.id
                    else -> false
                }

            override fun areContentsTheSame(oldItem: MockListItem, newItem: MockListItem): Boolean =
                oldItem == newItem
        }
    }
}
