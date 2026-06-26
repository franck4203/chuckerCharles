package com.chuckerteam.chucker.internal.ui.mock

import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.PopupMenu
import androidx.core.view.updatePaddingRelative
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.chuckerteam.chucker.R
import com.chuckerteam.chucker.databinding.ChuckerListItemJsonEntryBinding
import com.chuckerteam.chucker.internal.support.JsonEntry
import com.chuckerteam.chucker.internal.support.JsonValueType

internal class JsonBodyAdapter(
    private val onEditEntry: (entry: JsonEntry) -> Unit,
    private val onAddToBlock: (entry: JsonEntry) -> Unit,
    private val onEditKey: (entry: JsonEntry) -> Unit,
    private val onDuplicate: (entry: JsonEntry) -> Unit,
    private val onDelete: (entry: JsonEntry) -> Unit,
) : ListAdapter<JsonEntry, JsonBodyAdapter.ViewHolder>(DIFF_CALLBACK) {

    private var allEntries: List<JsonEntry> = emptyList()

    fun setEntries(entries: List<JsonEntry>) {
        allEntries = entries
        submitList(entries)
    }

    fun filter(query: String) {
        val filtered = if (query.isBlank()) {
            allEntries
        } else {
            allEntries.filter {
                it.path.contains(query, ignoreCase = true) || it.value.contains(query, ignoreCase = true)
            }
        }
        submitList(filtered)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ChuckerListItemJsonEntryBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) = holder.bind(getItem(position))

    inner class ViewHolder(private val binding: ChuckerListItemJsonEntryBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(entry: JsonEntry) {
            val context = binding.root.context
            val indentPx = context.resources.getDimensionPixelSize(R.dimen.chucker_doub_grid)
            binding.root.updatePaddingRelative(start = indentPx + entry.depth * indentPx)

            binding.jsonPath.text = entry.path
            binding.jsonValue.text = entry.value

            val isBlock = entry.valueType == JsonValueType.OBJECT || entry.valueType == JsonValueType.ARRAY

            val valueColor = when (entry.valueType) {
                JsonValueType.STRING -> context.getColor(R.color.chucker_json_value_color)
                JsonValueType.NUMBER -> context.getColor(R.color.chucker_json_digit_and_null_value_color)
                JsonValueType.BOOLEAN -> context.getColor(R.color.chucker_json_boolean_color)
                JsonValueType.NULL -> context.getColor(R.color.chucker_json_digit_and_null_value_color)
                JsonValueType.OBJECT, JsonValueType.ARRAY -> context.getColor(R.color.chucker_json_elements_color)
            }
            binding.jsonValue.setTextColor(valueColor)

            binding.jsonOverflow.setOnClickListener { anchor ->
                val popup = PopupMenu(anchor.context, anchor)
                popup.menu.add(0, MENU_EDIT, 0, R.string.chucker_mock_edit_value)
                if (entry.isKeyRenameable) {
                    popup.menu.add(0, MENU_RENAME, 1, R.string.chucker_mock_rename_key)
                }
                if (isBlock) {
                    popup.menu.add(0, MENU_ADD, 2, R.string.chucker_mock_add_to_block)
                }
                popup.menu.add(0, MENU_DUPLICATE, 3, R.string.chucker_mock_duplicate_node)
                popup.menu.add(0, MENU_DELETE, 4, R.string.chucker_mock_delete_node)
                popup.setOnMenuItemClickListener { item ->
                    when (item.itemId) {
                        MENU_EDIT -> onEditEntry(entry)
                        MENU_RENAME -> onEditKey(entry)
                        MENU_ADD -> onAddToBlock(entry)
                        MENU_DUPLICATE -> onDuplicate(entry)
                        MENU_DELETE -> onDelete(entry)
                    }
                    true
                }
                popup.show()
            }
        }
    }

    companion object {
        private const val MENU_EDIT = 1
        private const val MENU_RENAME = 2
        private const val MENU_ADD = 3
        private const val MENU_DUPLICATE = 4
        private const val MENU_DELETE = 5

        private val DIFF_CALLBACK = object : DiffUtil.ItemCallback<JsonEntry>() {
            override fun areItemsTheSame(oldItem: JsonEntry, newItem: JsonEntry) = oldItem.path == newItem.path
            override fun areContentsTheSame(oldItem: JsonEntry, newItem: JsonEntry) = oldItem == newItem
        }
    }
}
