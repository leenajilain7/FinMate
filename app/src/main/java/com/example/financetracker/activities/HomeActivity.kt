package com.example.financetracker

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.widget.ArrayAdapter
import android.widget.Spinner
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.example.financetracker.activities.AddTransactionActivity
import com.example.financetracker.activities.BudgetSetupActivity
import com.example.financetracker.activities.CategoryAnalysisActivity
import com.example.financetracker.activities.ExportImportActivity
import com.example.financetracker.databinding.ActivityHomeBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.*

class HomeActivity : AppCompatActivity() {

    private lateinit var binding: ActivityHomeBinding
    private lateinit var db: AppDatabase

    private var selectedMonth = SimpleDateFormat("MMMM", Locale.getDefault()).format(Date())
    private var selectedYear = Calendar.getInstance().get(Calendar.YEAR).toString()
    private val monthList = listOf(
        "January", "February", "March", "April", "May", "June",
        "July", "August", "September", "October", "November", "December"
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityHomeBinding.inflate(layoutInflater)
        setContentView(binding.root)

        db = AppDatabase.getDatabase(this)
        NotificationHelper.createNotificationChannel(this)

        val userPrefs = getSharedPreferences("FinMateUserData", MODE_PRIVATE)
        if (!userPrefs.getBoolean("is_logged_in", false)) {
            startActivity(Intent(this, LoginActivity::class.java))
            finish()
            return
        }

        binding.btnSelectDateRange.setOnClickListener {
            showMonthYearDialog()
        }

        binding.addTransactionButton.setOnClickListener {
            startActivity(Intent(this, AddTransactionActivity::class.java))
        }

        binding.transactionHistoryButton.setOnClickListener {
            startActivity(Intent(this, TransactionHistoryActivity::class.java))
        }

        binding.categoryAnalysisButton.setOnClickListener {
            startActivity(Intent(this, CategoryAnalysisActivity::class.java))
        }

        binding.budgetSetupButton.setOnClickListener {
            startActivity(Intent(this, BudgetSetupActivity::class.java))
        }

        binding.exportImportButton.setOnClickListener {
            startActivity(Intent(this, ExportImportActivity::class.java))
        }

        binding.bottomNavigation.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.home -> true
                R.id.history -> {
                    startActivity(Intent(this, TransactionHistoryActivity::class.java))
                    true
                }
                R.id.analysis -> {
                    startActivity(Intent(this, CategoryAnalysisActivity::class.java))
                    true
                }
                R.id.setting -> {
                    startActivity(Intent(this, SettingsActivity::class.java))
                    true
                }
                else -> false
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshUI()
    }

    private fun showMonthYearDialog() {
        val dialogLayout = LayoutInflater.from(this).inflate(R.layout.dialog_month_year_filter, null)

        val monthSpinner = dialogLayout.findViewById<Spinner>(R.id.spinnerMonth)
        val yearSpinner = dialogLayout.findViewById<Spinner>(R.id.spinnerYear)

        val monthAdapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, monthList)
        monthAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        monthSpinner.adapter = monthAdapter
        monthSpinner.setSelection(monthList.indexOf(selectedMonth))

        lifecycleScope.launch {
            val allTransactions = withContext(Dispatchers.IO) {
                db.transactionDao().getAll()
            }
            val yearList = allTransactions.mapNotNull {
                try {
                    val date = SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).parse(it.date)
                    SimpleDateFormat("yyyy", Locale.getDefault()).format(date!!)
                } catch (e: Exception) {
                    null
                }
            }.distinct().sortedDescending()

            val yearAdapter = ArrayAdapter(this@HomeActivity, android.R.layout.simple_spinner_item, yearList)
            yearAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
            yearSpinner.adapter = yearAdapter
            yearSpinner.setSelection(yearList.indexOf(selectedYear))

            AlertDialog.Builder(this@HomeActivity)
                .setTitle("Filter by Month & Year")
                .setView(dialogLayout)
                .setPositiveButton("Apply") { _, _ ->
                    selectedMonth = monthSpinner.selectedItem.toString()
                    selectedYear = yearSpinner.selectedItem.toString()
                    refreshUI()
                }
                .setNegativeButton("Cancel", null)
                .show()
        }
    }

    private fun refreshUI() {
        val prefs = getSharedPreferences("FinMatePrefs", MODE_PRIVATE)
        val currency = prefs.getString("currency", "LKR") ?: "LKR"

        lifecycleScope.launch {
            val allTransactions = withContext(Dispatchers.IO) {
                db.transactionDao().getAll()
            }

            val budgetJson = prefs.getString("monthly_budgets", "{}")
            val budgetMapType = object : com.google.gson.reflect.TypeToken<Map<String, Double>>() {}.type
            val budgetMap: Map<String, Double> = com.google.gson.Gson().fromJson(budgetJson, budgetMapType) ?: emptyMap()

            binding.textSelectedMonthYear.text = "$selectedYear $selectedMonth"

            val budgetKey = "${selectedYear}_${selectedMonth}"
            val budgetLimit = budgetMap[budgetKey] ?: 5000.0

            val sdf = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
            val monthFormatter = SimpleDateFormat("MMMM", Locale.getDefault())
            val yearFormatter = SimpleDateFormat("yyyy", Locale.getDefault())

            val transactions = allTransactions.filter {
                try {
                    val date = sdf.parse(it.date) ?: return@filter false
                    val txnMonth = monthFormatter.format(date)
                    val txnYear = yearFormatter.format(date)
                    txnMonth == selectedMonth && txnYear == selectedYear
                } catch (e: Exception) {
                    false
                }
            }

            val income = transactions.filter { it.type == "Income" }.sumOf { it.amount }
            val expense = transactions.filter { it.type == "Expense" }.sumOf { it.amount }.let { kotlin.math.abs(it) }
            val balance = income - expense
            val percentageUsed = if (budgetLimit > 0) ((expense / budgetLimit) * 100).toInt() else 0

            binding.balanceAmount.text = "$currency %.2f".format(balance)
            binding.incomeAmount.text = "$currency %.2f".format(income)
            binding.expenseAmount.text = "$currency %.2f".format(expense)
            binding.budgetProgressBar.progress = percentageUsed
            binding.budgetLimitText.text = "Budget Limit: $currency %.2f".format(budgetLimit)

            when {
                percentageUsed >= 100 -> {
                    val red = ContextCompat.getColor(this@HomeActivity, android.R.color.holo_red_dark)
                    binding.budgetWarning.text = "⚠ Budget Exceeded"
                    binding.budgetWarning.setTextColor(red)
                    binding.budgetProgressBar.setIndicatorColor(red)
                }
                percentageUsed >= 80 -> {
                    val orange = ContextCompat.getColor(this@HomeActivity, android.R.color.holo_orange_dark)
                    binding.budgetWarning.text = "⚠ Nearing Budget Limit"
                    binding.budgetWarning.setTextColor(orange)
                    binding.budgetProgressBar.setIndicatorColor(orange)
                }
                else -> {
                    val green = ContextCompat.getColor(this@HomeActivity, android.R.color.holo_green_dark)
                    binding.budgetWarning.text = "Good Standing"
                    binding.budgetWarning.setTextColor(green)
                    binding.budgetProgressBar.setIndicatorColor(green)
                }
            }

            if (expense > budgetLimit) {
                NotificationHelper.showBudgetExceededNotification(this@HomeActivity)
            }
        }
    }
}
