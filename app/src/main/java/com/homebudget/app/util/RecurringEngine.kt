package com.homebudget.app.util

import com.homebudget.app.model.RecurringRule
import com.homebudget.app.model.Transaction
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

object RecurringEngine {

    private fun nextOccurrence(rule: RecurringRule, fromDateStr: String): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT)
        val date = sdf.parse(fromDateStr) ?: Calendar.getInstance().time
        val cal = Calendar.getInstance().apply { time = date }

        if (rule.frequency == "monthly") {
            cal.add(Calendar.MONTH, 1)
            val maxDays = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
            val day = minOf(rule.dayOfMonth, maxDays)
            cal.set(Calendar.DAY_OF_MONTH, day)
        } else {
            cal.add(Calendar.DAY_OF_YEAR, 7)
        }
        return sdf.format(cal.time)
    }

    fun runRecurringEngine(
        rules: List<RecurringRule>,
        onNewTransactions: (List<Transaction>, List<RecurringRule>) -> Unit
    ) {
        val today = FormatUtils.todayISO()
        val newTxList = mutableListOf<Transaction>()
        val updatedRules = rules.toMutableList()
        var generated = 0

        for (i in updatedRules.indices) {
            val rule = updatedRules[i]
            if (!rule.active) continue
            var guard = 0
            var next = nextOccurrence(rule, rule.lastRun)
            var currentLastRun = rule.lastRun

            while (next <= today && guard < 60) {
                newTxList.add(
                    Transaction(
                        id = FormatUtils.generateUid(),
                        type = rule.type,
                        amount = rule.amount,
                        category = rule.category,
                        date = next,
                        note = rule.note,
                        createdAt = System.currentTimeMillis(),
                        recurringId = rule.id
                    )
                )
                currentLastRun = next
                generated++
                guard++
                next = nextOccurrence(rule, currentLastRun)
            }
            if (currentLastRun != rule.lastRun) {
                updatedRules[i] = rule.copy(lastRun = currentLastRun)
            }
        }

        if (generated > 0) {
            onNewTransactions(newTxList, updatedRules)
        }
    }
}
