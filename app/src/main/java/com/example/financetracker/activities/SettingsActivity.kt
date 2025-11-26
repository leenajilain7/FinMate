package com.example.financetracker

import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.text.InputType
import android.view.inputmethod.EditorInfo
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.example.financetracker.activities.CategoryAnalysisActivity
import com.example.financetracker.activities.ExportImportActivity
import com.example.financetracker.activities.HomeActivity
import com.example.financetracker.activities.LoginActivity
import com.example.financetracker.activities.TransactionHistoryActivity
import com.example.financetracker.databinding.ActivitySettingsBinding
import kotlinx.coroutines.launch

class SettingsActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySettingsBinding
    private lateinit var user: UserProfile
    private var isPasswordVisible = false
    private val db by lazy { AppDatabase.getDatabase(this) }
    private val dao by lazy { db.userProfileDao() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        NotificationHelper.createNotificationChannel(this)

        // Notification permission (for Android 13+)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 100)
            }
        }

        lifecycleScope.launch {
            user = dao.getLoggedInUser() ?: return@launch
            loadUserProfile()
            setupListeners()
        }
    }

    private fun loadUserProfile() {
        binding.tvUserName.text = "Name: ${user.fullName}"
        binding.tvEmail.text = "Email: ${user.email}"
        binding.tvPassword.setText(user.password)
        binding.tvPassword.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        binding.tvPassword.setSelection(user.password.length)
        binding.currencyInput.setText(user.currency, false)

        val currencyOptions = listOf("LKR", "USD", "EUR", "INR", "GBP", "AUD")
        ArrayAdapter(this, android.R.layout.simple_dropdown_item_1line, currencyOptions).also { adapter ->
            binding.currencyInput.setAdapter(adapter)
            binding.currencyInput.setOnFocusChangeListener { _, hasFocus ->
                if (hasFocus) binding.currencyInput.showDropDown()
            }
            binding.currencyInput.inputType = EditorInfo.TYPE_NULL
        }
    }

    private fun setupListeners() {
        binding.backArrow.setOnClickListener {
            startActivity(Intent(this, HomeActivity::class.java))
            finish()
        }

        binding.exportImportButton.setOnClickListener {
            startActivity(Intent(this, ExportImportActivity::class.java))
        }

        binding.saveButton.setOnClickListener {
            val selectedCurrency = binding.currencyInput.text.toString()
            lifecycleScope.launch {
                user = user.copy(currency = selectedCurrency)
                dao.insertOrUpdate(user)
                Toast.makeText(this@SettingsActivity, "Currency saved: $selectedCurrency", Toast.LENGTH_SHORT).show()
            }
        }

        binding.logoutButton.setOnClickListener { showLogoutConfirmationDialog() }
        binding.resetButton.setOnClickListener { showPasswordConfirmationDialog() }
        binding.resetPasswordButton.setOnClickListener { showResetPasswordDialog() }

        binding.togglePasswordVisibility.setOnClickListener {
            isPasswordVisible = !isPasswordVisible
            binding.tvPassword.inputType = if (isPasswordVisible)
                InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
            else
                InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD

            binding.tvPassword.setSelection(binding.tvPassword.text.length)
        }

        binding.bottomNavigation.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.home -> startActivity(Intent(this, HomeActivity::class.java))
                R.id.history -> startActivity(Intent(this, TransactionHistoryActivity::class.java))
                R.id.analysis -> startActivity(Intent(this, CategoryAnalysisActivity::class.java))
                R.id.setting -> {} // already here
            }
            true
        }
    }

    private fun showResetPasswordDialog() {
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val currentInput = EditText(context).apply {
                hint = "Current Password"
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            }
            val newInput = EditText(context).apply {
                hint = "New Password"
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            }
            addView(currentInput)
            addView(newInput)
            setPadding(50, 20, 50, 10)
        }

        AlertDialog.Builder(this)
            .setTitle("Reset Password")
            .setView(layout)
            .setPositiveButton("Reset") { _, _ ->
                if (currentInput.text.toString() == user.password) {
                    lifecycleScope.launch {
                        user = user.copy(password = newInput.text.toString())
                        dao.insertOrUpdate(user)
                        loadUserProfile()
                        Toast.makeText(this@SettingsActivity, "Password updated!", Toast.LENGTH_SHORT).show()
                    }
                } else {
                    Toast.makeText(this, "Incorrect password", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showPasswordConfirmationDialog() {
        val input = EditText(this).apply {
            hint = "Enter your password"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }

        AlertDialog.Builder(this)
            .setTitle("Confirm Reset")
            .setView(input)
            .setPositiveButton("Confirm") { _, _ ->
                if (input.text.toString() == user.password) showFinalResetConfirmation()
                else Toast.makeText(this, "Incorrect password", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showFinalResetConfirmation() {
        val input = EditText(this).apply {
            hint = "Type RESET to confirm"
            inputType = InputType.TYPE_CLASS_TEXT
        }

        AlertDialog.Builder(this)
            .setTitle("Final Confirmation")
            .setView(input)
            .setPositiveButton("Reset") { _, _ ->
                if (input.text.toString().equals("RESET", true)) {
                    lifecycleScope.launch {
                        dao.deleteAll()
                        Toast.makeText(this@SettingsActivity, "All data has been reset", Toast.LENGTH_SHORT).show()
                        NotificationHelper.sendNotification(this@SettingsActivity, "Reset", "All data deleted")
                        startActivity(Intent(this@SettingsActivity, LoginActivity::class.java))
                        finish()
                    }
                } else {
                    Toast.makeText(this, "Cancelled", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showLogoutConfirmationDialog() {
        AlertDialog.Builder(this)
            .setTitle("Confirm Logout")
            .setMessage("Are you sure you want to logout?")
            .setPositiveButton("Yes") { _, _ ->
                lifecycleScope.launch {
                    dao.logoutAll()
                    NotificationHelper.sendNotification(this@SettingsActivity, "Logout", "You are logged out.")
                    startActivity(Intent(this@SettingsActivity, LoginActivity::class.java))
                    finish()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }
}
