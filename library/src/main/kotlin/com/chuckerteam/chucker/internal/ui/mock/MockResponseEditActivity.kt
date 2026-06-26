package com.chuckerteam.chucker.internal.ui.mock

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.MenuItem
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.ArrayAdapter
import android.widget.LinearLayout
import androidx.activity.viewModels
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.widget.SearchView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.recyclerview.widget.DividerItemDecoration
import com.chuckerteam.chucker.R
import com.chuckerteam.chucker.databinding.ChuckerActivityMockEditBinding
import com.chuckerteam.chucker.internal.support.JsonBodyHelper
import com.chuckerteam.chucker.internal.support.JsonEntry
import com.chuckerteam.chucker.internal.support.JsonValueType
import com.chuckerteam.chucker.internal.ui.BaseChuckerActivity
import com.google.android.material.textfield.TextInputEditText
import org.json.JSONObject

internal class MockResponseEditActivity : BaseChuckerActivity() {
    private lateinit var binding: ChuckerActivityMockEditBinding
    private lateinit var jsonAdapter: JsonBodyAdapter

    /** JSON string kept in sync as the user edits values in Pretty mode. */
    private var currentPrettyJson: String = ""
    private var rootIsArray: Boolean = false

    private val viewModel: MockResponseEditViewModel by viewModels {
        val mockId = intent.getLongExtra(EXTRA_MOCK_ID, -1L).takeIf { it > 0L }
        MockResponseEditViewModelFactory(mockId)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ChuckerActivityMockEditBinding.inflate(layoutInflater)
        setContentView(binding.root)

        WindowCompat.setDecorFitsSystemWindows(window, false)
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { view, windowInsets ->
            val insets = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars())
            binding.appBarLayout.updatePadding(top = insets.top)
            view.updatePadding(bottom = insets.bottom)
            WindowInsetsCompat.CONSUMED
        }

        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)

        setupMethodDropdown()
        setupJsonAdapter()
        setupBodyModeToggle()
        setupSearch()
        prefillFromIntent()

        viewModel.mock.observe(this) { mock ->
            if (mock != null && savedInstanceState == null) {
                binding.editName.setText(mock.name)
                binding.editUrlPattern.setText(mock.urlPattern)
                binding.editMethod.setText(mock.method ?: "")
                binding.editStatusCode.setText(mock.statusCode.toString())
                binding.editContentType.setText(mock.contentType)
                binding.editResponseBody.setText(mock.responseBody ?: "")
            }
        }

        binding.saveButton.setOnClickListener { save() }
        binding.bodyModeToggle.check(R.id.btnBodyRaw)
    }

    private fun setupMethodDropdown() {
        val methods = listOf("", "GET", "POST", "PUT", "PATCH", "DELETE", "HEAD", "OPTIONS")
        val adapter = ArrayAdapter(this, android.R.layout.simple_dropdown_item_1line, methods)
        binding.editMethod.setAdapter(adapter)
    }

    private fun setupJsonAdapter() {
        jsonAdapter = JsonBodyAdapter(
            onEditEntry = { entry -> showEditDialog(entry) },
            onAddToBlock = { entry -> showAddDialog(entry.path, isArray = entry.valueType == JsonValueType.ARRAY) },
            onEditKey = { entry -> showRenameKeyDialog(entry) },
            onDuplicate = { entry ->
                currentPrettyJson = JsonBodyHelper.duplicateNode(currentPrettyJson, entry.path)
                populatePrettyEntries()
            },
            onDelete = { entry ->
                currentPrettyJson = JsonBodyHelper.deleteNode(currentPrettyJson, entry.path)
                populatePrettyEntries()
            },
        )
        binding.jsonEntriesList.apply {
            adapter = jsonAdapter
            addItemDecoration(DividerItemDecoration(this@MockResponseEditActivity, DividerItemDecoration.VERTICAL))
        }
        binding.jsonAddRoot.setOnClickListener { showAddDialog(path = "", isArray = rootIsArray) }
    }

    private fun setupBodyModeToggle() {
        binding.bodyModeToggle.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!isChecked) return@addOnButtonCheckedListener
            when (checkedId) {
                R.id.btnBodyRaw -> switchToRaw()
                R.id.btnBodyPretty -> switchToPretty()
            }
        }
    }

    private fun setupSearch() {
        binding.jsonSearch.setOnQueryTextListener(object : SearchView.OnQueryTextListener {
            override fun onQueryTextSubmit(query: String?) = true
            override fun onQueryTextChange(newText: String?): Boolean {
                jsonAdapter.filter(newText ?: "")
                return true
            }
        })
    }

    private fun switchToRaw() {
        if (currentPrettyJson.isNotEmpty()) {
            binding.editResponseBody.setText(currentPrettyJson)
        }
        binding.rawBodyContainer.isVisible = true
        binding.prettyBodyContainer.isVisible = false
    }

    private fun switchToPretty() {
        val rawBody = binding.editResponseBody.text.toString()
        binding.rawBodyContainer.isVisible = false
        binding.prettyBodyContainer.isVisible = true

        if (rawBody.isBlank() || !JsonBodyHelper.isValidJson(rawBody)) {
            binding.jsonInvalidNotice.isVisible = true
            binding.jsonEntriesList.isVisible = false
            binding.jsonAddRoot.isVisible = false
            currentPrettyJson = rawBody
            return
        }

        binding.jsonInvalidNotice.isVisible = false
        binding.jsonEntriesList.isVisible = true
        binding.jsonAddRoot.isVisible = true
        currentPrettyJson = rawBody
        rootIsArray = JsonBodyHelper.rootIsArray(rawBody)
        populatePrettyEntries()
    }

    private fun populatePrettyEntries() {
        jsonAdapter.setEntries(JsonBodyHelper.flatten(currentPrettyJson))
    }

    // ── Edit dialog (primitives + blocks) ────────────────────────────────────────

    private fun showEditDialog(entry: JsonEntry) {
        val isBlock = entry.valueType == JsonValueType.OBJECT || entry.valueType == JsonValueType.ARRAY
        val initialText = if (isBlock) {
            // Prettify the raw JSON of the block for readability
            runCatching { JSONObject(entry.rawJsonValue!!).toString(2) }.getOrDefault(entry.rawJsonValue ?: entry.value)
        } else {
            entry.value
        }

        val editText = makeEditText(initialText, multiline = isBlock)

        val title = if (isBlock) {
            getString(R.string.chucker_mock_edit_block_title, entry.path)
        } else {
            getString(R.string.chucker_mock_edit_value_title, entry.path)
        }

        AlertDialog.Builder(this)
            .setTitle(title)
            .setView(editText)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                currentPrettyJson = JsonBodyHelper.updateValue(currentPrettyJson, entry.path, editText.text.toString())
                populatePrettyEntries()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    // ── Rename key dialog ─────────────────────────────────────────────────────────

    private fun showRenameKeyDialog(entry: JsonEntry) {
        val currentKey = entry.path.substringAfterLast('.')
        val editText = makeEditText(currentKey, multiline = false)
        AlertDialog.Builder(this)
            .setTitle(getString(R.string.chucker_mock_rename_key_title, currentKey))
            .setView(editText)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                val newKey = editText.text.toString().trim()
                if (newKey.isNotBlank() && newKey != currentKey) {
                    currentPrettyJson = JsonBodyHelper.renameKey(currentPrettyJson, entry.path, newKey)
                    populatePrettyEntries()
                }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    // ── Add dialog (add key/item to an object or array) ───────────────────────────

    private fun showAddDialog(path: String, isArray: Boolean) {
        val padding = resources.getDimensionPixelSize(R.dimen.chucker_doub_grid)
        val halfPadding = resources.getDimensionPixelSize(R.dimen.chucker_base_grid)

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(padding, halfPadding, padding, 0)
        }

        val keyEdit = if (!isArray) {
            TextInputEditText(this).apply {
                hint = getString(R.string.chucker_mock_key_name)
                maxLines = 1
                container.addView(this, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            }
        } else null

        val valueEdit = TextInputEditText(this).apply {
            hint = getString(R.string.chucker_mock_add_value)
            setSingleLine(false)
            minLines = 2
            maxLines = 8
            container.addView(this, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
                topMargin = if (!isArray) halfPadding else 0
            })
        }

        val title = if (path.isEmpty()) {
            getString(R.string.chucker_mock_add_root)
        } else {
            getString(R.string.chucker_mock_add_key_title, path)
        }

        AlertDialog.Builder(this)
            .setTitle(title)
            .setView(container)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                val rawValue = valueEdit.text.toString()
                currentPrettyJson = if (!isArray && keyEdit != null) {
                    val key = keyEdit.text.toString().trim()
                    if (key.isNotBlank()) JsonBodyHelper.addToObject(currentPrettyJson, path, key, rawValue)
                    else currentPrettyJson
                } else {
                    JsonBodyHelper.addToArray(currentPrettyJson, path, rawValue)
                }
                populatePrettyEntries()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun makeEditText(text: String, multiline: Boolean): TextInputEditText {
        val padding = resources.getDimensionPixelSize(R.dimen.chucker_doub_grid)
        return TextInputEditText(this).apply {
            setText(text)
            if (multiline) { setSingleLine(false); minLines = 4; maxLines = 16 }
            else { maxLines = 4 }
            setPadding(padding, padding, padding, resources.getDimensionPixelSize(R.dimen.chucker_base_grid))
        }
    }

    private fun prefillFromIntent() {
        val urlPattern = intent.getStringExtra(EXTRA_URL_PATTERN) ?: return
        if (binding.editUrlPattern.text.isNullOrEmpty()) {
            binding.editUrlPattern.setText(urlPattern)
            binding.editStatusCode.setText(intent.getIntExtra(EXTRA_STATUS_CODE, 200).toString())
            binding.editContentType.setText(intent.getStringExtra(EXTRA_CONTENT_TYPE) ?: "application/json")
            binding.editResponseBody.setText(intent.getStringExtra(EXTRA_RESPONSE_BODY) ?: "")
        }
    }

    private fun save() {
        val urlPattern = binding.editUrlPattern.text.toString().trim()
        if (urlPattern.isBlank()) {
            binding.editUrlPattern.error = getString(R.string.chucker_mock_url_required)
            return
        }
        val bodyToSave = if (binding.prettyBodyContainer.isVisible && currentPrettyJson.isNotEmpty()) {
            currentPrettyJson
        } else {
            binding.editResponseBody.text.toString().takeIf { it.isNotBlank() }
        }
        val mockId = intent.getLongExtra(EXTRA_MOCK_ID, 0L)
        viewModel.save(
            name = binding.editName.text.toString().trim(),
            urlPattern = urlPattern,
            method = binding.editMethod.text.toString().trim().takeIf { it.isNotBlank() },
            statusCode = binding.editStatusCode.text.toString().toIntOrNull() ?: 200,
            responseBody = bodyToSave,
            contentType = binding.editContentType.text.toString().trim(),
            currentId = mockId,
        )
        finish()
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean =
        when (item.itemId) {
            android.R.id.home -> { finish(); true }
            else -> super.onOptionsItemSelected(item)
        }

    companion object {
        private const val EXTRA_MOCK_ID = "mock_id"
        private const val EXTRA_URL_PATTERN = "url_pattern"
        private const val EXTRA_STATUS_CODE = "status_code"
        private const val EXTRA_CONTENT_TYPE = "content_type"
        private const val EXTRA_RESPONSE_BODY = "response_body"

        fun start(context: Context, mockId: Long?) {
            val intent = Intent(context, MockResponseEditActivity::class.java)
            mockId?.let { intent.putExtra(EXTRA_MOCK_ID, it) }
            context.startActivity(intent)
        }

        fun startWithPrefill(
            context: Context,
            urlPattern: String,
            statusCode: Int,
            contentType: String?,
            responseBody: String?,
        ) {
            context.startActivity(
                Intent(context, MockResponseEditActivity::class.java).apply {
                    putExtra(EXTRA_URL_PATTERN, urlPattern)
                    putExtra(EXTRA_STATUS_CODE, statusCode)
                    putExtra(EXTRA_CONTENT_TYPE, contentType ?: "application/json")
                    putExtra(EXTRA_RESPONSE_BODY, responseBody)
                },
            )
        }
    }
}
