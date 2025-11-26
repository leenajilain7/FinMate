package com.example.financetracker

@Entity(tableName = "user_profiles")
data class UserProfile(
    @PrimaryKey val email: String,
    val fullName: String,
    val password: String,
    val currency: String,
    val isLoggedIn: Boolean
)
