package com.example.financetracker

import android.app.DatePickerDialog
import android.content.Intent
import android.os.Bundle
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.example.financetracker.databinding.ActivityAddTransactionBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.*

class AddTransactionActivity : AppCompatActivity() {

    private lateinit var binding: ActivityAddTransactionBinding
    private val calendar = Calendar.getInstance()
    private val dateFormat = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())

    private var editMode = false
    private var editTransactionId: Int = -1

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityAddTransactionBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupBottomNavigation()
        setupCategoryDropdown()
        setupDatePicker()
        setupBackButton()
        handleEditMode()
        setupButtonListeners()
    }

    private fun setupBottomNavigation() {
        binding.bottomNavigation.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.home -> { startActivity(Intent(this, HomeActivity::class.java)); true }
                R.id.history -> { startActivity(Intent(this, TransactionHistoryActivity::class.java)); true }
                R.id.analysis -> { startActivity(Intent(this, CategoryAnalysisActivity::class.java)); true }
                R.id.setting -> { startActivity(Intent(this, SettingsActivity::class.java)); true }
                else -> false
            }
        }
    }

    private fun setupCategoryDropdown() {
        val categories = listOf("Food", "Transport", "Shopping", "Health", "Bills")
        val adapter = ArrayAdapter(this, android.R.layout.simple_dropdown_item_1line, categories)
        binding.categorySpinner.setAdapter(adapter)

        binding.categorySpinner.setOnFocusChangeListener { _, hasFocus ->
            if (hasFocus) binding.categorySpinner.showDropDown()
        }
        binding.categorySpinner.setOnClickListener {
            binding.categorySpinner.showDropDown()
        }
    }

    private fun setupDatePicker() {
        binding.dateTextView.setOnClickListener {
            val datePicker = DatePickerDialog(
                this,
                { _, year, month, dayOfMonth ->
                    calendar.set(year, month, dayOfMonth)
                    binding.dateTextView.text = dateFormat.format(calendar.time)
                },
                calendar.get(Calendar.YEAR),
                calendar.get(Calendar.MONTH),
                calendar.get(Calendar.DAY_OF_MONTH)
            )
            datePicker.show()
        }
    }

    private fun setupBackButton() {
        binding.backArrow.setOnClickListener {
            finish()
        }
    }

    private fun handleEditMode() {
        editMode = intent.getBooleanExtra("editMode", false)
        if (editMode) {
            editTransactionId = intent.getIntExtra("transactionId", -1)
            lifecycleScope.launch {
                val transaction = withContext(Dispatchers.IO) {
                    AppDatabase.getDatabase(this@AddTransactionActivity).transactionDao().getTransactionById(editTransactionId)
                }
                transaction?.let {
                    binding.titleEditText.setText(it.title)
                    binding.amountEditText.setText(kotlin.math.abs(it.amount).toString())
                    binding.dateTextView.text = it.date
                    if (it.type == "Income") binding.incomeRadioButton.isChecked = true
                    else binding.expenseRadioButton.isChecked = true
                    binding.categorySpinner.setText(it.category, false)
                }
            }
        } else {
            binding.dateTextView.text = dateFormat.format(calendar.time)
        }
    }

    private fun setupButtonListeners() {
        binding.saveButton.setOnClickListener {
            val title = binding.titleEditText.text.toString().trim()
            val amountStr = binding.amountEditText.text.toString().trim()
            val category = binding.categorySpinner.text.toString().trim()
            val date = binding.dateTextView.text.toString().trim()
            val isIncome = binding.incomeRadioButton.isChecked

            if (title.isEmpty() || amountStr.isEmpty() || category.isEmpty() || date.isEmpty()) {
                Toast.makeText(this, "Please fill in all fields", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            val amount = amountStr.toDoubleOrNull()
            if (amount == null || amount <= 0) {
                Toast.makeText(this, "Invalid amount", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            val finalAmount = if (isIncome) amount else -amount
            val type = if (isIncome) "Income" else "Expense"

            val transaction = Transaction(
                id = if (editMode) editTransactionId else 0,
                title = title,
                amount = finalAmount,
                category = category,
                date = date,
                type = type
            )

            lifecycleScope.launch {
                withContext(Dispatchers.IO) {
                    val dao = AppDatabase.getDatabase(this@AddTransactionActivity).transactionDao()
                    if (editMode) dao.update(transaction) else dao.insert(transaction)
                }
                Toast.makeText(this@AddTransactionActivity, "Transaction saved", Toast.LENGTH_SHORT).show()
                startActivity(Intent(this@AddTransactionActivity, TransactionHistoryActivity::class.java))
                finish()
            }
        }

        binding.cancelButton.setOnClickListener {
            finish()
        }
    }
}
