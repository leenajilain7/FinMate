package com.example.financetracker

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "budget")
data class Budget(
    @PrimaryKey val key: String, // Format: "2025_April"
    val amount: Double,
    val currency: String
)