package com.homebudget.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.homebudget.app.model.AppSettings
import com.homebudget.app.model.CategoryData
import com.homebudget.app.model.Transaction
import com.homebudget.app.util.FormatUtils

@Composable
fun HistoryScreen(
    transactions: List<Transaction>,
    settings: AppSettings,
    onEditTransaction: (Transaction) -> Unit
) {
    var selectedMonth by remember { mutableStateOf(FormatUtils.monthKey(FormatUtils.todayISO())) }
    var selectedType by remember { mutableStateOf("all") } // "all", "expense", "income"
    var selectedCat by remember { mutableStateOf("all") }

    val todayMonth = FormatUtils.monthKey(FormatUtils.todayISO())

    val filteredList = remember(transactions, selectedMonth, selectedType, selectedCat) {
        transactions.filter { FormatUtils.monthKey(it.date) == selectedMonth }
            .filter { if (selectedType == "all") true else it.type == selectedType }
            .filter { if (selectedCat == "all") true else it.category == selectedCat }
            .sortedWith(compareByDescending<Transaction> { it.date }.thenByDescending { it.createdAt })
    }

    val grouped = remember(filteredList) {
        filteredList.groupBy { it.date }
    }

    val availableCategories = remember(selectedType) {
        when (selectedType) {
            "income" -> CategoryData.INCOME_CATEGORIES
            "expense" -> CategoryData.EXPENSE_CATEGORIES
            else -> CategoryData.ALL_CATEGORIES
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        // Month switcher
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = { selectedMonth = FormatUtils.shiftMonth(selectedMonth, -1) },
                modifier = Modifier.testTag("history_month_prev")
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Previous Month")
            }

            Text(
                text = FormatUtils.monthLabel(selectedMonth),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            )

            IconButton(
                onClick = {
                    if (selectedMonth < todayMonth) {
                        selectedMonth = FormatUtils.shiftMonth(selectedMonth, 1)
                    }
                },
                enabled = selectedMonth < todayMonth,
                modifier = Modifier.testTag("history_month_next")
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = "Next Month",
                    tint = if (selectedMonth < todayMonth) MaterialTheme.colorScheme.onBackground else androidx.compose.ui.graphics.Color.Transparent
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Type Filter Chips
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = selectedType == "all",
                onClick = { selectedType = "all"; selectedCat = "all" },
                label = { Text("All") },
                modifier = Modifier.testTag("filter_type_all")
            )
            FilterChip(
                selected = selectedType == "expense",
                onClick = { selectedType = "expense"; selectedCat = "all" },
                label = { Text("Expenses") },
                modifier = Modifier.testTag("filter_type_expense")
            )
            FilterChip(
                selected = selectedType == "income",
                onClick = { selectedType = "income"; selectedCat = "all" },
                label = { Text("Income") },
                modifier = Modifier.testTag("filter_type_income")
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Category Filter Chips
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                FilterChip(
                    selected = selectedCat == "all",
                    onClick = { selectedCat = "all" },
                    label = { Text("All categories") }
                )
            }
            items(availableCategories, key = { it.id }) { cat ->
                FilterChip(
                    selected = selectedCat == cat.id,
                    onClick = { selectedCat = cat.id },
                    label = { Text("${cat.emoji} ${cat.name}") }
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (grouped.isEmpty()) {
            Text(
                text = "No transactions match this filter",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                modifier = Modifier.padding(top = 24.dp)
            )
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                grouped.forEach { (dateStr, itemsForDate) ->
                    val dayTotal = itemsForDate.sumOf { if (it.type == "income") it.amount else -it.amount }

                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = FormatUtils.formatShortDate(dateStr),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
                            )
                            Text(
                                text = FormatUtils.formatAmount(dayTotal, settings.currency),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
                            )
                        }
                    }

                    items(itemsForDate, key = { it.id }) { tx ->
                        TransactionItemRow(tx = tx, currency = settings.currency, onClick = { onEditTransaction(tx) })
                    }
                }
            }
        }
    }
}
