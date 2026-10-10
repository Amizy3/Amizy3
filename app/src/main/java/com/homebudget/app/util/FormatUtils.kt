package com.homebudget.app.util

import com.homebudget.app.model.CategoryData
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object FormatUtils {

    fun formatAmount(amount: Double, currencyCode: String): String {
        val symbol = CategoryData.CURRENCIES[currencyCode] ?: "$currencyCode "
        val absVal = Math.abs(amount)
        val formatter = NumberFormat.getNumberInstance(Locale.getDefault()).apply {
            minimumFractionDigits = 2
            maximumFractionDigits = 2
        }
        val formatted = formatter.format(absVal)
        val sign = if (amount < 0) "-" else ""
        return "$sign$symbol$formatted"
    }

    fun todayISO(): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT)
        return sdf.format(Date())
    }

    fun monthKey(dateStr: String): String {
        return if (dateStr.length >= 7) dateStr.substring(0, 7) else todayISO().substring(0, 7)
    }

    fun monthLabel(mKey: String): String {
        val parts = mKey.split("-")
        if (parts.size != 2) return mKey
        val year = parts[0].toIntOrNull() ?: return mKey
        val month = parts[1].toIntOrNull() ?: return mKey

        val cal = Calendar.getInstance()
        cal.set(Calendar.YEAR, year)
        cal.set(Calendar.MONTH, month - 1)
        cal.set(Calendar.DAY_OF_MONTH, 1)

        val sdf = SimpleDateFormat("MMMM yyyy", Locale.getDefault())
        return sdf.format(cal.time)
    }

    fun daysInMonth(mKey: String): Int {
        val parts = mKey.split("-")
        if (parts.size != 2) return 30
        val year = parts[0].toIntOrNull() ?: 2026
        val month = parts[1].toIntOrNull() ?: 8

        val cal = Calendar.getInstance()
        cal.set(Calendar.YEAR, year)
        cal.set(Calendar.MONTH, month - 1)
        return cal.getActualMaximum(Calendar.DAY_OF_MONTH)
    }

    fun shiftMonth(mKey: String, delta: Int): String {
        val parts = mKey.split("-")
        if (parts.size != 2) return mKey
        val year = parts[0].toIntOrNull() ?: return mKey
        val month = parts[1].toIntOrNull() ?: return mKey

        val cal = Calendar.getInstance()
        cal.set(Calendar.YEAR, year)
        cal.set(Calendar.MONTH, month - 1 + delta)
        cal.set(Calendar.DAY_OF_MONTH, 1)

        val sdf = SimpleDateFormat("yyyy-MM", Locale.ROOT)
        return sdf.format(cal.time)
    }

    fun formatShortDate(dateStr: String): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT)
        val outSdf = SimpleDateFormat("MMM d", Locale.getDefault())
        return try {
            val date = sdf.parse(dateStr)
            if (date != null) outSdf.format(date) else dateStr
        } catch (e: Exception) {
            dateStr
        }
    }

    fun generateUid(): String {
        return "tx_" + System.currentTimeMillis().toString(36) + "_" + (100000..999999).random().toString(36)
    }
}
