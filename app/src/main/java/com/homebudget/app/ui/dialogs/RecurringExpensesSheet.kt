package com.homebudget.app.ui.dialogs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.homebudget.app.model.CategoryData
import com.homebudget.app.model.RecurringRule
import com.homebudget.app.ui.theme.ExpenseRed
import com.homebudget.app.ui.theme.IncomeGreen
import com.homebudget.app.ui.theme.PrimaryGreen
import com.homebudget.app.util.FormatUtils

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecurringExpensesSheet(
    rules: List<RecurringRule>,
    currency: String,
    sheetState: SheetState,
    onDismiss: () -> Unit,
    onToggleRule: (String) -> Unit,
    onDeleteRule: (String) -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = "Recurring Expenses",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
            )

            if (rules.isEmpty()) {
                Text(
                    text = "🔁 No recurring expenses yet. Turn on \"Repeat\" when adding a transaction.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                    modifier = Modifier.padding(vertical = 24.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(rules, key = { it.id }) { rule ->
                        val category = CategoryData.getCategory(rule.category)
                        val isIncome = rule.type == "income"

                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = if (rule.active) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surface.copy(alpha = 0.5f)
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("recurring_item_${rule.id}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .padding(14.dp)
                                    .fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(category.emoji, fontSize = 20.sp)
                                Spacer(modifier = Modifier.width(12.dp))

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${category.name}${if (rule.note.isNotBlank()) " · " + rule.note else ""}",
                                        fontWeight = FontWeight.SemiBold,
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                    val freqStr = if (rule.frequency == "monthly") "Monthly (day ${rule.dayOfMonth})" else "Weekly"
                                    Text(
                                        text = "$freqStr · next ${FormatUtils.formatShortDate(rule.lastRun)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                                    )
                                }

                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = "${if (isIncome) "+" else "-"}${FormatUtils.formatAmount(rule.amount, currency)}",
                                        color = if (isIncome) IncomeGreen else ExpenseRed,
                                        fontWeight = FontWeight.Bold,
                                        style = MaterialTheme.typography.bodyMedium
                                    )

                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Switch(
                                            checked = rule.active,
                                            onCheckedChange = { onToggleRule(rule.id) },
                                            colors = SwitchDefaults.colors(checkedThumbColor = PrimaryGreen)
                                        )

                                        IconButton(onClick = { onDeleteRule(rule.id) }) {
                                            Icon(
                                                Icons.Default.Delete,
                                                contentDescription = "Delete Rule",
                                                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Button(
                onClick = onDismiss,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
            ) {
                Text("Close")
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}
