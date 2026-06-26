package com.chuckerteam.chucker.internal.ui.mock

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.recyclerview.widget.DividerItemDecoration
import com.chuckerteam.chucker.R
import com.chuckerteam.chucker.databinding.ChuckerActivityMockListBinding
import com.chuckerteam.chucker.internal.ui.BaseChuckerActivity

internal class MockResponseListActivity : BaseChuckerActivity() {
    private val viewModel: MockResponseViewModel by viewModels()
    private lateinit var binding: ChuckerActivityMockListBinding
    private lateinit var adapter: MockResponseAdapter

    private val exportLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri ?: return@registerForActivityResult
        val mocks = viewModel.mocks.value ?: emptyList()
        viewModel.exportMocks(mocks, uri, contentResolver) { success ->
            val msg = if (success) getString(R.string.chucker_mock_export_success, mocks.size) else getString(R.string.chucker_mock_export_error)
            Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
        }
    }

    private val importLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@registerForActivityResult
        viewModel.importMocks(uri, contentResolver) { count ->
            val msg = if (count >= 0) getString(R.string.chucker_mock_import_success, count) else getString(R.string.chucker_mock_import_error)
            Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ChuckerActivityMockListBinding.inflate(layoutInflater)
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

        adapter = MockResponseAdapter(
            onEdit = { mock -> MockResponseEditActivity.start(this, mock.id) },
            onDelete = { mock -> viewModel.delete(mock) },
            onToggle = { mock -> viewModel.toggleEnabled(mock) },
            onActivate = { mock -> viewModel.activateInGroup(mock) },
        )

        binding.mocksRecyclerView.apply {
            addItemDecoration(DividerItemDecoration(this@MockResponseListActivity, DividerItemDecoration.VERTICAL))
            adapter = this@MockResponseListActivity.adapter
        }

        viewModel.mocks.observe(this) { mocks ->
            adapter.submitMocks(mocks)
        }
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.chucker_mock_list, menu)
        return super.onCreateOptionsMenu(menu)
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean =
        when (item.itemId) {
            R.id.add_mock -> { MockResponseEditActivity.start(this, null); true }
            R.id.export_mocks -> { exportLauncher.launch("chucker_mocks.json"); true }
            R.id.import_mocks -> { importLauncher.launch(arrayOf("application/json", "*/*")); true }
            else -> super.onOptionsItemSelected(item)
        }

    companion object {
        fun start(context: Context) {
            context.startActivity(Intent(context, MockResponseListActivity::class.java))
        }
    }
}
