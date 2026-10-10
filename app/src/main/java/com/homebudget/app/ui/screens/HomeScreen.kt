package com.homebudget.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.homebudget.app.model.AppSettings
import com.homebudget.app.model.CategoryData
import com.homebudget.app.model.RecurringRule
import com.homebudget.app.model.Transaction
import com.homebudget.app.ui.theme.ExpenseRed
import com.homebudget.app.ui.theme.IncomeGreen
import com.homebudget.app.ui.theme.PrimaryGreen
import com.homebudget.app.util.FormatUtils
import java.util.Calendar

@Composable
fun HomeScreen(
    transactions: List<Transaction>,
    recurringRules: List<RecurringRule>,
    settings: AppSettings,
    onAddClick: () -> Unit,
    onEditTransaction: (Transaction) -> Unit
) {
    var selectedMonth by remember { mutableStateOf(FormatUtils.monthKey(FormatUtils.todayISO())) }
    val todayMonth = FormatUtils.monthKey(FormatUtils.todayISO())

    val monthTransactions = remember(transactions, selectedMonth) {
        transactions.filter { FormatUtils.monthKey(it.date) == selectedMonth }
    }

    val totalIncome = remember(monthTransactions) {
        monthTransactions.filter { it.type == "income" }.sumOf { it.amount }
    }
    val totalExpense = remember(monthTransactions) {
        monthTransactions.filter { it.type == "expense" }.sumOf { it.amount }
    }
    val totalSaved = totalIncome - totalExpense
    val savingsRate = if (totalIncome > 0) ((totalSaved / totalIncome) * 100).coerceIn(0.0, 100.0) else 0.0

    // Top categories
    val byCategory = remember(monthTransactions) {
        monthTransactions.filter { it.type == "expense" }
            .groupBy { it.category }
            .mapValues { entry -> entry.value.sumOf { it.amount } }
            .entries.sortedByDescending { it.value }
            .take(6)
    }

    // Trend: last 6 months
    val trendMonths = remember(selectedMonth) {
        (5 downTo 0).map { FormatUtils.shiftMonth(selectedMonth, -it) }
    }
    val trendData = remember(transactions, trendMonths) {
        trendMonths.map { m ->
            val list = transactions.filter { FormatUtils.monthKey(it.date) == m }
            val inc = list.filter { it.type == "income" }.sumOf { it.amount }
            val exp = list.filter { it.type == "expense" }.sumOf { it.amount }
            inc - exp
        }
    }

    // Insight calculation
    val isCurrentMonth = selectedMonth == todayMonth
    val insightText = remember(isCurrentMonth, totalExpense) {
        if (isCurrentMonth && totalExpense > 0) {
            val cal = Calendar.getInstance()
            val elapsedDays = cal.get(Calendar.DAY_OF_MONTH)
            val totalDays = FormatUtils.daysInMonth(selectedMonth)
            if (elapsedDays > 0) {
                val dailyAvg = totalExpense / elapsedDays
                val projected = dailyAvg * totalDays
                "Spending ${FormatUtils.formatAmount(dailyAvg, settings.currency)}/day so far. At this pace you'll spend about ${FormatUtils.formatAmount(projected, settings.currency)} this month."
            } else null
        } else null
    }

    val recentTxs = remember(monthTransactions) {
        monthTransactions.take(5)
    }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(
                onClick = onAddClick,
                containerColor = PrimaryGreen,
                contentColor = Color.White,
                modifier = Modifier.testTag("fab_add_transaction")
            ) {
                Icon(Icons.Default.Add, contentDescription = "Add Transaction")
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item { Spacer(modifier = Modifier.height(8.dp)) }

            // Month Switcher Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { selectedMonth = FormatUtils.shiftMonth(selectedMonth, -1) },
                        modifier = Modifier.testTag("month_prev_btn")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Previous Month")
                    }

                    Text(
                        text = FormatUtils.monthLabel(selectedMonth),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onBackground
                    )

                    IconButton(
                        onClick = {
                            if (selectedMonth < todayMonth) {
                                selectedMonth = FormatUtils.shiftMonth(selectedMonth, 1)
                            }
                        },
                        enabled = selectedMonth < todayMonth,
                        modifier = Modifier.testTag("month_next_btn")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = "Next Month",
                            tint = if (selectedMonth < todayMonth) MaterialTheme.colorScheme.onBackground else Color.Transparent
                        )
                    }
                }
            }

            // Summary Card
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = PrimaryGreen),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().testTag("summary_card")
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Text(
                            text = if (isCurrentMonth) "Saved so far this month" else "Saved this month",
                            color = Color.White.copy(alpha = 0.85f),
                            style = MaterialTheme.typography.bodyMedium
                        )

                        Text(
                            text = FormatUtils.formatAmount(totalSaved, settings.currency),
                            color = Color.White,
                            style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold),
                            modifier = Modifier.padding(vertical = 4.dp)
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFF31C48D))
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Income", color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp)
                                }
                                Text(
                                    FormatUtils.formatAmount(totalIncome, settings.currency),
                                    color = Color.White,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 14.sp
                                )
                            }

                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFFF87171))
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Expenses", color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp)
                                }
                                Text(
                                    FormatUtils.formatAmount(totalExpense, settings.currency),
                                    color = Color.White,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 14.sp
                                )
                            }

                            Column {
                                Text("Savings rate", color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp)
                                Text(
                                    "${savingsRate.toInt()}%",
                                    color = Color.White,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 14.sp
                                )
                            }
                        }

                        if (settings.goal > 0) {
                            Spacer(modifier = Modifier.height(16.dp))
                            val goalPct = (totalSaved / settings.goal).coerceIn(0.0, 1.0).toFloat()
                            LinearProgressIndicator(
                                progress = { goalPct },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(3.dp)),
                                color = Color(0xFF31C48D),
                                trackColor = Color.White.copy(alpha = 0.3f)
                            )
                            Text(
                                text = "${FormatUtils.formatAmount(totalSaved.coerceAtLeast(0.0), settings.currency)} of ${FormatUtils.formatAmount(settings.goal, settings.currency)} goal (${(goalPct * 100).toInt()}%)",
                                color = Color.White.copy(alpha = 0.85f),
                                fontSize = 11.sp,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                    }
                }
            }

            // Insight Box
            if (insightText != null) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().testTag("insight_card")
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("📊", fontSize = 20.sp)
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = insightText,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }
            }

            // 6-Month Trend Chart
            item {
                Column {
                    Text(
                        text = "6-Month Trend",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(120.dp)
                                .padding(16.dp),
                            horizontalArrangement = Arrangement.SpaceAround,
                            verticalAlignment = Alignment.Bottom
                        ) {
                            val maxVal = trendData.maxOfOrNull { Math.abs(it) }?.coerceAtLeast(1.0) ?: 1.0
                            trendMonths.forEachIndexed { i, mKey ->
                                val valSaved = trendData[i]
                                val barHeight = ((Math.abs(valSaved) / maxVal) * 60).coerceAtLeast(4.0).dp
                                val barColor = if (valSaved < 0) ExpenseRed else IncomeGreen
                                val monthName = mKey.split("-").getOrNull(1)?.toIntOrNull()?.let { mNum ->
                                    val cal = Calendar.getInstance().apply { set(Calendar.MONTH, mNum - 1) }
                                    cal.getDisplayName(Calendar.MONTH, Calendar.SHORT, java.util.Locale.getDefault())
                                } ?: ""

                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Bottom
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .width(20.dp)
                                            .height(barHeight)
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(barColor)
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = monthName,
                                        fontSize = 10.sp,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Top Categories
            item {
                Column {
                    Text(
                        text = "Top Categories",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        modifier = Modifier.padding(bottom = 8.dp)
                    )

                    if (byCategory.isEmpty()) {
                        Text(
                            text = "No expenses logged this month yet",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            byCategory.forEach { (catId, amount) ->
                                val category = CategoryData.getCategory(catId)
                                val pct = if (totalExpense > 0) ((amount / totalExpense) * 100).toInt() else 0

                                Card(
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text(category.emoji, fontSize = 16.sp)
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Text(category.name, fontWeight = FontWeight.Medium)
                                            }
                                            Text(
                                                FormatUtils.formatAmount(amount, settings.currency),
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(6.dp))
                                        LinearProgressIndicator(
                                            progress = { pct / 100f },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(4.dp)
                                                .clip(RoundedCornerShape(2.dp)),
                                            color = PrimaryGreen,
                                            trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Recent Activity
            item {
                Text(
                    text = "Recent Activity",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    modifier = Modifier.padding(bottom = 4.dp)
                )
            }

            if (recentTxs.isEmpty()) {
                item {
                    Text(
                        text = "No transactions yet — tap + to add one",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                    )
                }
            } else {
                items(recentTxs, key = { it.id }) { tx ->
                    TransactionItemRow(tx = tx, currency = settings.currency, onClick = { onEditTransaction(tx) })
                }
            }

            item { Spacer(modifier = Modifier.height(64.dp)) }
        }
    }
}

@Composable
fun TransactionItemRow(
    tx: Transaction,
    currency: String,
    onClick: () -> Unit
) {
    val category = remember(tx.category) { CategoryData.getCategory(tx.category) }
    val isIncome = tx.type == "income"

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .testTag("tx_item_${tx.id}")
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Text(category.emoji, fontSize = 20.sp)
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = category.name,
                        fontWeight = FontWeight.SemiBold,
                        style = MaterialTheme.typography.bodyLarge
                    )
                    if (tx.recurringId != null) {
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            Icons.Default.Repeat,
                            contentDescription = "Recurring",
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                        )
                    }
                }
                Text(
                    text = if (tx.note.isNotBlank()) tx.note else FormatUtils.formatShortDate(tx.date),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                )
            }

            Text(
                text = "${if (isIncome) "+" else "-"}${FormatUtils.formatAmount(tx.amount, currency)}",
                color = if (isIncome) IncomeGreen else ExpenseRed,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.bodyLarge
            )
        }
    }
}
