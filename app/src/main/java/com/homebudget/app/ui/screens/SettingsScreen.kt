package com.homebudget.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.homebudget.app.model.AppSettings
import com.homebudget.app.model.CategoryData
import com.homebudget.app.model.RecurringRule
import com.homebudget.app.ui.theme.ExpenseRed

@Composable
fun SettingsScreen(
    settings: AppSettings,
    recurringRules: List<RecurringRule>,
    transactionCount: Int,
    onSetCurrency: (String) -> Unit,
    onSetGoal: (Double) -> Unit,
    onOpenRecurringSheet: () -> Unit,
    onOpenImportCsvDialog: () -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onClearAllData: () -> Unit
) {
    var showCurrencyDropdown by remember { mutableStateOf(false) }
    var showClearConfirm by remember { mutableStateOf(false) }
    var goalInput by remember(settings.goal) { mutableStateOf(if (settings.goal > 0) settings.goal.toInt().toString() else "") }

    val activeRecurringCount = remember(recurringRules) { recurringRules.count { it.active } }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                text = "Settings",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                modifier = Modifier.padding(bottom = 8.dp)
            )
        }

        // Currency Setting
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showCurrencyDropdown = true }
                    .testTag("setting_currency_row")
            ) {
                Row(
                    modifier = Modifier
                        .padding(16.dp)
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Currency", fontWeight = FontWeight.SemiBold)
                        Text(
                            "Used for all amounts",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "${settings.currency} (${CategoryData.CURRENCIES[settings.currency] ?: ""})",
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Icon(Icons.Default.ChevronRight, contentDescription = null)
                    }

                    DropdownMenu(
                        expanded = showCurrencyDropdown,
                        onDismissRequest = { showCurrencyDropdown = false }
                    ) {
                        CategoryData.CURRENCIES.keys.forEach { curr ->
                            DropdownMenuItem(
                                text = { Text("$curr (${CategoryData.CURRENCIES[curr]})") },
                                onClick = {
                                    onSetCurrency(curr)
                                    showCurrencyDropdown = false
                                }
                            )
                        }
                    }
                }
            }
        }

        // Savings Goal Setting
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .padding(16.dp)
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Monthly savings goal", fontWeight = FontWeight.SemiBold)
                        Text(
                            "Shown as progress on Home",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                        )
                    }

                    OutlinedTextField(
                        value = goalInput,
                        onValueChange = { input ->
                            goalInput = input
                            val num = input.toDoubleOrNull() ?: 0.0
                            onSetGoal(num)
                        },
                        placeholder = { Text("0") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth(0.35f)
                            .testTag("goal_input_field")
                    )
                }
            }
        }

        // Recurring Expenses Setting
        item {
            SettingActionRow(
                title = "Recurring expenses",
                subtitle = "$activeRecurringCount active · manage repeats",
                icon = Icons.Default.Repeat,
                onClick = onOpenRecurringSheet,
                testTag = "setting_recurring_row"
            )
        }

        // PDF / CSV / JSON Import Setting
        item {
            SettingActionRow(
                title = "Import statement (PDF, CSV, JSON)",
                subtitle = "Auto-extract transactions from bank or card statements",
                icon = Icons.Default.Description,
                onClick = onOpenImportCsvDialog,
                testTag = "setting_import_csv_row"
            )
        }

        // Backup Export Setting
        item {
            SettingActionRow(
                title = "Export backup",
                subtitle = "$transactionCount transactions · save as JSON",
                icon = Icons.Default.Download,
                onClick = onExportBackup,
                testTag = "setting_export_row"
            )
        }

        // Backup Import Setting
        item {
            SettingActionRow(
                title = "Import backup",
                subtitle = "Restore from a JSON file",
                icon = Icons.Default.FileUpload,
                onClick = onImportBackup,
                testTag = "setting_import_row"
            )
        }

        // Clear All Data
        item {
            SettingActionRow(
                title = "Delete all data",
                subtitle = "Erase everything on this device",
                icon = Icons.Default.Delete,
                onClick = { showClearConfirm = true },
                titleColor = ExpenseRed,
                testTag = "setting_clear_row"
            )
        }

        item {
            Text(
                text = "All data is stored locally on this device. Nothing is uploaded anywhere.",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
        }
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text("Delete all data?") },
            text = { Text("Are you sure you want to delete all transactions, tasks, and settings? This action cannot be undone.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onClearAllData()
                        showClearConfirm = false
                    }
                ) {
                    Text("Delete All", color = ExpenseRed, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
fun SettingActionRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit,
    titleColor: Color = MaterialTheme.colorScheme.onSurface,
    testTag: String = ""
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .padding(16.dp)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.SemiBold, color = titleColor)
                Text(
                    subtitle,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                )
            }
            Icon(
                icon,
                contentDescription = null,
                tint = if (titleColor == ExpenseRed) ExpenseRed else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
            )
        }
    }
}
