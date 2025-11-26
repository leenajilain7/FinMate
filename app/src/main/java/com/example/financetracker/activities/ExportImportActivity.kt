package com.example.financetracker

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.financetracker.databinding.ActivityExportImportBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.apache.poi.ss.usermodel.WorkbookFactory
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import java.text.SimpleDateFormat
import java.util.*

class ExportImportActivity : AppCompatActivity() {

    private lateinit var binding: ActivityExportImportBinding
    private val exportRequestCode = 102
    private val importRequestCode = 101
    private lateinit var transactionAdapter: MonthlyTransactionAdapter
    private lateinit var importedFileAdapter: ImportedFileAdapter
    private val importedFileList = mutableListOf<ImportedFile>()
    private lateinit var db: AppDatabase

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityExportImportBinding.inflate(layoutInflater)
        setContentView(binding.root)

        db = AppDatabase.getDatabase(this)

        binding.backArrow.setOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }

        binding.exportTextButton.setOnClickListener {
            val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
                putExtra(Intent.EXTRA_TITLE, "transactions.xlsx")
            }
            startActivityForResult(intent, exportRequestCode)
        }

        binding.importButton.setOnClickListener {
            val intent = Intent(Intent.ACTION_GET_CONTENT).apply {
                type = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
            }
            startActivityForResult(intent, importRequestCode)
        }

        binding.bottomNavigation.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.home -> startActivity(Intent(this, HomeActivity::class.java))
                R.id.history -> startActivity(Intent(this, TransactionHistoryActivity::class.java))
                R.id.analysis -> startActivity(Intent(this, CategoryAnalysisActivity::class.java))
                R.id.setting -> startActivity(Intent(this, SettingsActivity::class.java))
            }
            true
        }

        binding.recyclerImportedFiles.layoutManager = LinearLayoutManager(this)
        binding.recyclerImportedFileNames.layoutManager = LinearLayoutManager(this)
        importedFileAdapter = ImportedFileAdapter(importedFileList)
        binding.recyclerImportedFileNames.adapter = importedFileAdapter
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data ?: return

        when (requestCode) {
            exportRequestCode -> if (resultCode == Activity.RESULT_OK) exportToExcel(uri)
            importRequestCode -> if (resultCode == Activity.RESULT_OK) {
                importFromExcel(uri)
                displayImportedFileNames(uri)
            }
        }
    }

    private fun exportToExcel(uri: Uri) {
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val transactions = db.transactionDao().getAll()
                val sdf = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
                val monthFormat = SimpleDateFormat("MMMM yyyy", Locale.getDefault())
                val grouped = transactions.groupBy {
                    try {
                        val date = sdf.parse(it.date)
                        monthFormat.format(date!!)
                    } catch (e: Exception) {
                        "Unknown"
                    }
                }

                val workbook = XSSFWorkbook()
                grouped.toSortedMap().forEach { (monthYear, txns) ->
                    val sheetName = monthYear.take(31)
                    val sheet = workbook.createSheet(sheetName)

                    val headerRow = sheet.createRow(0)
                    listOf("Title", "Amount", "Category", "Date", "Type").forEachIndexed { index, title ->
                        headerRow.createCell(index).setCellValue(title)
                    }

                    txns.forEachIndexed { index, txn ->
                        val row = sheet.createRow(index + 1)
                        row.createCell(0).setCellValue(txn.title)
                        row.createCell(1).setCellValue(txn.amount)
                        row.createCell(2).setCellValue(txn.category)
                        row.createCell(3).setCellValue(txn.date)
                        row.createCell(4).setCellValue(txn.type)
                    }
                }

                withContext(Dispatchers.Main) {
                    contentResolver.openOutputStream(uri)?.use {
                        workbook.write(it)
                        workbook.close()
                        showExportSuccessDialog()
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(this@ExportImportActivity, "Export failed: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun importFromExcel(uri: Uri) {
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val transactions = mutableListOf<Transaction>()
                contentResolver.openInputStream(uri)?.use { input ->
                    val workbook = WorkbookFactory.create(input)
                    for (sheetIndex in 0 until workbook.numberOfSheets) {
                        val sheet = workbook.getSheetAt(sheetIndex)
                        if (sheet.physicalNumberOfRows == 0) continue
                        for (i in 1..sheet.lastRowNum) {
                            val row = sheet.getRow(i) ?: continue
                            val txn = Transaction(
                                title = row.getCell(0)?.stringCellValue ?: "Unknown",
                                amount = row.getCell(1)?.numericCellValue ?: 0.0,
                                category = row.getCell(2)?.stringCellValue ?: "Unknown",
                                date = row.getCell(3)?.stringCellValue ?: "Unknown",
                                type = row.getCell(4)?.stringCellValue ?: "Unknown"
                            )
                            transactions.add(txn)
                        }
                    }
                    workbook.close()
                }
                db.transactionDao().insertAll(transactions)
                val groupedItems = groupTransactionsByMonth(transactions)
                withContext(Dispatchers.Main) {
                    transactionAdapter = MonthlyTransactionAdapter(groupedItems, {}, {})
                    binding.recyclerImportedFiles.adapter = transactionAdapter
                    Toast.makeText(this@ExportImportActivity, "Imported successfully!", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(this@ExportImportActivity, "Import failed: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun displayImportedFileNames(uri: Uri) {
        val fileName = getFileNameFromUri(uri) ?: "imported_file.xlsx"
        binding.importedFilesLabel.visibility = View.VISIBLE
        binding.recyclerImportedFileNames.visibility = View.VISIBLE
        importedFileList.add(ImportedFile(fileName))
        importedFileAdapter.notifyItemInserted(importedFileList.size - 1)
    }

    private fun getFileNameFromUri(uri: Uri): String? {
        var name: String? = null
        contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (cursor.moveToFirst()) name = cursor.getString(nameIndex)
        }
        return name
    }

    private fun showExportSuccessDialog() {
        AlertDialog.Builder(this)
            .setTitle("Export Successful")
            .setMessage("Your transactions have been saved as an Excel file.")
            .setPositiveButton("OK", null)
            .show()
    }

    private fun groupTransactionsByMonth(transactions: List<Transaction>): List<MonthlyTransactionItem> {
        val groupedList = mutableListOf<MonthlyTransactionItem>()
        val sdf = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
        val monthFormat = SimpleDateFormat("MMMM yyyy", Locale.getDefault())

        val grouped = transactions.groupBy {
            try {
                val date = sdf.parse(it.date)
                monthFormat.format(date!!)
            } catch (e: Exception) {
                "Unknown"
            }
        }

        grouped.toSortedMap(compareByDescending { it }).forEach { (month, txns) ->
            groupedList.add(MonthlyTransactionItem.Header(month))
            txns.forEach {
                groupedList.add(MonthlyTransactionItem.TransactionItem(it))
            }
        }

        return groupedList
    }
}