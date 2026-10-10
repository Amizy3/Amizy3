package com.homebudget.app.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "transactions")
data class Transaction(
    @PrimaryKey val id: String,
    val type: String, // "expense" or "income"
    val amount: Double,
    val category: String,
    val date: String, // YYYY-MM-DD
    val note: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val recurringId: String? = null,
    val importKey: String? = null
)

@Entity(tableName = "tasks")
data class Task(
    @PrimaryKey val id: String,
    val text: String,
    val done: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "recurring_rules")
data class RecurringRule(
    @PrimaryKey val id: String,
    val type: String, // "expense" or "income"
    val amount: Double,
    val category: String,
    val note: String = "",
    val frequency: String, // "weekly" or "monthly"
    val dayOfMonth: Int = 1,
    val weekday: Int = 0,
    val startDate: String,
    val active: Boolean = true,
    var lastRun: String
)

data class AppSettings(
    val currency: String = "USD",
    val goal: Double = 0.0
)

data class Category(
    val id: String,
    val name: String,
    val emoji: String,
    val isExpense: Boolean
)

object CategoryData {
    val EXPENSE_CATEGORIES = listOf(
        Category("groceries", "Groceries", "🛒", true),
        Category("housing", "Housing", "🏠", true),
        Category("utilities", "Utilities", "💡", true),
        Category("transport", "Transport", "🚗", true),
        Category("dining", "Dining Out", "🍽️", true),
        Category("health", "Health", "🏥", true),
        Category("shopping", "Shopping", "🛍️", true),
        Category("entertainment", "Fun", "🎬", true),
        Category("subscriptions", "Subscriptions", "🔁", true),
        Category("debt", "Debt", "💳", true),
        Category("family", "Family", "👨‍👩‍👧", true),
        Category("other_exp", "Other", "➕", true)
    )

    val INCOME_CATEGORIES = listOf(
        Category("salary", "Salary", "💼", false),
        Category("freelance", "Freelance", "🧾", false),
        Category("gift", "Gift", "🎁", false),
        Category("refund", "Refund", "↩️", false),
        Category("investment", "Investment", "📈", false),
        Category("other_inc", "Other", "➕", false)
    )

    val ALL_CATEGORIES = EXPENSE_CATEGORIES + INCOME_CATEGORIES

    fun getCategory(id: String): Category {
        return ALL_CATEGORIES.find { it.id == id }
            ?: Category(id, id.replaceFirstChar { it.uppercase() }, "➕", true)
    }

    val CURRENCIES = mapOf(
        "USD" to "$",
        "EUR" to "€",
        "GBP" to "£",
        "EGP" to "E£",
        "SAR" to "﷼",
        "AED" to "د.إ",
        "INR" to "₹",
        "JPY" to "¥",
        "CAD" to "$",
        "AUD" to "$"
    )
}
