package com.example.financetracker

import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.inputmethod.EditorInfo
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.example.financetracker.databinding.ActivityBudgetSetupBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.*

class BudgetSetupActivity : AppCompatActivity() {

    private lateinit var binding: ActivityBudgetSetupBinding
    private lateinit var db: AppDatabase
    private lateinit var budgetDao: BudgetDao
    private lateinit var transactionDao: TransactionDao

    private val monthList = listOf(
        "January", "February", "March", "April", "May", "June",
        "July", "August", "September", "October", "November", "December"
    )

    private val currentYear = Calendar.getInstance().get(Calendar.YEAR)
    private var selectedMonth = SimpleDateFormat("MMMM", Locale.getDefault()).format(Date())
    private var selectedYear = currentYear.toString()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityBudgetSetupBinding.inflate(layoutInflater)
        setContentView(binding.root)

        db = AppDatabase.getDatabase(this)
        budgetDao = db.budgetDao()
        transactionDao = db.transactionDao()

        // Setup dropdowns
        setupDropdowns()

        // Auto-refresh
        val autoRefreshWatcher = object : TextWatcher {
            override fun afterTextChanged(s: Editable?) {
                selectedMonth = binding.monthInput.text.toString()
                selectedYear = binding.yearInput.text.toString()
                if (selectedMonth.isNotBlank() && selectedYear.isNotBlank()) {
                    updateFieldsForSelectedPeriod()
                }
            }

            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
        }

        binding.monthInput.addTextChangedListener(autoRefreshWatcher)
        binding.yearInput.addTextChangedListener(autoRefreshWatcher)

        binding.backArrow.setOnClickListener {
            startActivity(Intent(this, HomeActivity::class.java))
            finish()
        }

        binding.saveButton.setOnClickListener {
            saveBudget()
        }

        setupNavigation()
        updateFieldsForSelectedPeriod()
    }

    private fun setupDropdowns() {
        val monthAdapter = ArrayAdapter(this, android.R.layout.simple_dropdown_item_1line, monthList)
        binding.monthInput.setAdapter(monthAdapter)
        binding.monthInput.setText(selectedMonth, false)

        val yearList = (currentYear downTo currentYear - 10).map { it.toString() }
        val yearAdapter = ArrayAdapter(this, android.R.layout.simple_dropdown_item_1line, yearList)
        binding.yearInput.setAdapter(yearAdapter)
        binding.yearInput.setText(selectedYear, false)

        val currencyOptions = listOf("LKR", "USD", "EUR", "INR", "GBP", "AUD")
        val currencyAdapter = ArrayAdapter(this, android.R.layout.simple_dropdown_item_1line, currencyOptions)
        binding.currencyInput.setAdapter(currencyAdapter)
        binding.currencyInput.inputType = EditorInfo.TYPE_NULL
    }

    private fun setupNavigation() {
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

    private fun updateFieldsForSelectedPeriod() {
        val key = "${selectedYear}_$selectedMonth"
        lifecycleScope.launch {
            val budget = withContext(Dispatchers.IO) { budgetDao.getBudgetByKey(key) }
            val totalExpense = withContext(Dispatchers.IO) {
                val sdf = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
                val transactions = transactionDao.getAllTransactions()
                transactions.filter {
                    try {
                        val date = sdf.parse(it.date)
                        val txnMonth = SimpleDateFormat("MMMM", Locale.getDefault()).format(date!!)
                        val txnYear = SimpleDateFormat("yyyy", Locale.getDefault()).format(date)
                        it.type.equals("Expense", true) && txnMonth == selectedMonth && txnYear == selectedYear
                    } catch (e: Exception) { false }
                }.sumOf { kotlin.math.abs(it.amount) }
            }

            binding.budgetInput.setText(budget?.amount?.toString() ?: "")
            binding.currencyInput.setText(budget?.currency ?: "", false)
            binding.currentMonthStatus.text = "Total Spending in $selectedMonth $selectedYear: ${budget?.currency ?: "LKR"} %.2f".format(totalExpense)
        }
    }

    private fun saveBudget() {
        val budgetText = binding.budgetInput.text.toString()
        val currency = binding.currencyInput.text.toString()
        selectedMonth = binding.monthInput.text.toString()
        selectedYear = binding.yearInput.text.toString()

        if (budgetText.isEmpty() || currency.isEmpty() || selectedMonth.isEmpty() || selectedYear.isEmpty()) {
            Toast.makeText(this, "Please fill all fields", Toast.LENGTH_SHORT).show()
            return
        }

        val budgetAmount = budgetText.toDoubleOrNull()
        if (budgetAmount == null) {
            Toast.makeText(this, "Invalid budget amount", Toast.LENGTH_SHORT).show()
            return
        }

        val key = "${selectedYear}_$selectedMonth"
        val budget = Budget(key, budgetAmount, currency)

        lifecycleScope.launch(Dispatchers.IO) {
            budgetDao.insertBudget(budget)
        }

        Toast.makeText(this, "Budget saved for $selectedMonth $selectedYear: $currency $budgetAmount", Toast.LENGTH_SHORT).show()
        finish()
    }
}
