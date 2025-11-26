package com.example.financetracker

import com.example.financetracker.models.Transaction

sealed class MonthlyTransactionItem {
    data class Header(val month: String) : MonthlyTransactionItem()
    data class TransactionItem(val transaction: Transaction) : MonthlyTransactionItem()
}
