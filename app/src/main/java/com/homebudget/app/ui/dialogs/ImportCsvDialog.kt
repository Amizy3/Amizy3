package com.homebudget.app.ui.dialogs

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.Code
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.homebudget.app.model.CategoryData
import com.homebudget.app.ui.theme.ExpenseRed
import com.homebudget.app.ui.theme.IncomeGreen
import com.homebudget.app.ui.theme.PrimaryGreen
import com.homebudget.app.util.FormatUtils
import com.homebudget.app.util.ImportItem
import kotlinx.coroutines.launch

@Composable
fun ImportCsvDialog(
    importItems: List<ImportItem>,
    importSignFlip: Boolean,
    importMode: String,
    currency: String,
    onParseText: (String) -> String?,
    onParseFileUri: suspend (Uri) -> String?,
    onToggleSignFlip: (Boolean) -> Unit,
    onToggleItemInclude: (Int, Boolean) -> Unit,
    onUpdateItemCategory: (Int, String) -> Unit,
    onConfirmImport: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var rawInputText by remember { mutableStateOf("") }
    var parseError by remember { mutableStateOf<String?>(null) }
    var isLoadingFile by remember { mutableStateOf(false) }
    var isPreviewing by remember(importItems) { mutableStateOf(importItems.isNotEmpty()) }
    var inputTab by remember { mutableStateOf(0) } // 0 = File Picker (PDF/CSV/JSON), 1 = Paste Direct

    // General file picker supporting PDF, CSV, JSON, and text
    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            isLoadingFile = true
            parseError = null
            scope.launch {
                val err = onParseFileUri(uri)
                isLoadingFile = false
                if (err != null) {
                    parseError = err
                } else {
                    isPreviewing = true
                }
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (isPreviewing) "Review & Import Transactions" else "Import Bank & Card Statements",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 500.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (!isPreviewing) {
                    // Tab Selector: Upload File vs Paste Text/JSON/CSV
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        SegmentedButton(
                            selected = inputTab == 0,
                            onClick = { inputTab = 0; parseError = null },
                            shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2)
                        ) {
                            Text("📄 Upload File", fontSize = 12.sp)
                        }
                        SegmentedButton(
                            selected = inputTab == 1,
                            onClick = { inputTab = 1; parseError = null },
                            shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2)
                        ) {
                            Text("📋 Paste Text/JSON", fontSize = 12.sp)
                        }
                    }

                    if (inputTab == 0) {
                        // File Upload Options
                        Card(
                            colors = CardDefaults.cardColors(containerColor = PrimaryGreen.copy(alpha = 0.12f)),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    try {
                                        filePicker.launch(arrayOf(
                                            "application/pdf",
                                            "text/csv",
                                            "text/comma-separated-values",
                                            "application/json",
                                            "text/plain",
                                            "*/*"
                                        ))
                                    } catch (e: Exception) {
                                        parseError = "Could not open document picker: ${e.message}"
                                    }
                                }
                                .testTag("upload_statement_file_card")
                        ) {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(PrimaryGreen),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.FileUpload,
                                        contentDescription = "Upload Document",
                                        tint = Color.White,
                                        modifier = Modifier.size(26.dp)
                                    )
                                }

                                Spacer(modifier = Modifier.width(14.dp))

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Select Statement File",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = "Supports PDF, CSV, and JSON exports from any bank or credit card.",
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f)
                                    )
                                }
                            }
                        }

                        // Feature Badges
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FormatBadge(label = "PDF Statements", icon = Icons.Default.Description)
                            FormatBadge(label = "CSV Spreadsheets", icon = Icons.Default.TableChart)
                            FormatBadge(label = "JSON Exports", icon = Icons.Default.Code)
                        }

                        if (isLoadingFile) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 12.dp)
                            ) {
                                CircularProgressIndicator(
                                    color = PrimaryGreen,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    "Extracting & categorizing statement...",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    } else {
                        // Paste direct text, CSV, or JSON
                        Text(
                            text = "Paste your statement text, CSV table, or JSON records below:",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f)
                        )

                        OutlinedTextField(
                            value = rawInputText,
                            onValueChange = { rawInputText = it; parseError = null },
                            placeholder = {
                                Text(
                                    "Paste CSV, JSON, or statement lines:\n" +
                                    "2026-08-01, Grocery Store, -45.50\n" +
                                    "2026-08-02, Salary Deposit, +2500.00\n\n" +
                                    "Or JSON:\n" +
                                    "[{\"date\":\"2026-08-01\", \"description\":\"Amazon\", \"amount\":-29.99}]",
                                    fontSize = 11.sp
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp)
                                .testTag("statement_paste_input"),
                            maxLines = 10
                        )

                        // Sample template quick button
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(
                                onClick = {
                                    rawInputText = """
Date, Description, Amount
2026-08-01, Whole Foods Market, -84.20
2026-08-02, Monthly Paycheck Direct Deposit, 3200.00
2026-08-03, Shell Gas Station, -45.00
2026-08-04, Netflix Subscription, -15.99
2026-08-05, Starbucks Coffee, -6.50
                                    """.trimIndent()
                                    parseError = null
                                }
                            ) {
                                Text("Insert Sample CSV", fontSize = 11.sp, color = PrimaryGreen)
                            }
                        }
                    }

                    if (parseError != null) {
                        Text(
                            text = parseError!!,
                            color = ExpenseRed,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                } else {
                    // Preview Screen
                    if (importMode == "single") {
                        Text(
                            "Amounts polarity / card mapping:",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            SegmentedButton(
                                selected = !importSignFlip,
                                onClick = { onToggleSignFlip(false) },
                                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2)
                            ) {
                                Text("Checking (Negative = Exp)", fontSize = 11.sp)
                            }
                            SegmentedButton(
                                selected = importSignFlip,
                                onClick = { onToggleSignFlip(true) },
                                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2)
                            ) {
                                Text("Credit Card (Positive = Exp)", fontSize = 11.sp)
                            }
                        }
                    }

                    val totalSelected = importItems.count { it.include }
                    val totalExpenses = importItems.filter { it.include && it.type == "expense" }.sumOf { it.amount }
                    val totalIncome = importItems.filter { it.include && it.type == "income" }.sumOf { it.amount }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "$totalSelected / ${importItems.size} selected",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "-${FormatUtils.formatAmount(totalExpenses, currency)}",
                                color = ExpenseRed,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "+${FormatUtils.formatAmount(totalIncome, currency)}",
                                color = IncomeGreen,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    // Transaction preview list
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .heightIn(max = 280.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        itemsIndexed(importItems) { idx, item ->
                            ImportRowItem(
                                item = item,
                                currency = currency,
                                onToggleInclude = { inc -> onToggleItemInclude(idx, inc) },
                                onCategorySelected = { cat -> onUpdateItemCategory(idx, cat) }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (!isPreviewing) {
                if (inputTab == 1) {
                    Button(
                        onClick = {
                            val err = onParseText(rawInputText)
                            if (err != null) {
                                parseError = err
                            } else {
                                isPreviewing = true
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryGreen),
                        modifier = Modifier.testTag("statement_parse_btn")
                    ) {
                        Text("Parse & Review", color = Color.White)
                    }
                } else {
                    Button(
                        onClick = {
                            try {
                                filePicker.launch(arrayOf(
                                    "application/pdf",
                                    "text/csv",
                                    "text/comma-separated-values",
                                    "application/json",
                                    "text/plain",
                                    "*/*"
                                ))
                            } catch (e: Exception) {
                                parseError = "Could not launch file picker: ${e.message}"
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryGreen),
                        modifier = Modifier.testTag("select_statement_file_btn")
                    ) {
                        Text("Select Document File", color = Color.White)
                    }
                }
            } else {
                val selectedCount = importItems.count { it.include }
                Button(
                    onClick = {
                        onConfirmImport()
                        onDismiss()
                    },
                    enabled = selectedCount > 0,
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryGreen),
                    modifier = Modifier.testTag("import_confirm_btn")
                ) {
                    Text("Import $selectedCount Transactions", color = Color.White)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(if (isPreviewing) "Back / Cancel" else "Cancel")
            }
        }
    )
}

@Composable
private fun FormatBadge(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
            .padding(horizontal = 6.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(13.dp),
            tint = PrimaryGreen
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(text = label, fontSize = 10.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
fun ImportRowItem(
    item: ImportItem,
    currency: String,
    onToggleInclude: (Boolean) -> Unit,
    onCategorySelected: (String) -> Unit
) {
    var showCategoryMenu by remember { mutableStateOf(false) }
    val currentCategory = remember(item.category) { CategoryData.getCategory(item.category) }
    val isIncome = item.type == "income"
    val categories = if (isIncome) CategoryData.INCOME_CATEGORIES else CategoryData.EXPENSE_CATEGORIES

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(
                if (item.isDuplicate) MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.25f)
                else MaterialTheme.colorScheme.surface
            )
            .border(
                width = 0.5.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                shape = RoundedCornerShape(8.dp)
            )
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(
            checked = item.include,
            onCheckedChange = onToggleInclude
        )

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.description,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp,
                maxLines = 1
            )

            Text(
                text = "${FormatUtils.formatShortDate(item.date)}${if (item.isDuplicate) " · duplicate" else ""}",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
            )

            Spacer(modifier = Modifier.height(2.dp))

            Box {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .clickable { showCategoryMenu = true }
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("${currentCategory.emoji} ${currentCategory.name}", fontSize = 11.sp)
                }

                DropdownMenu(
                    expanded = showCategoryMenu,
                    onDismissRequest = { showCategoryMenu = false }
                ) {
                    categories.forEach { c ->
                        DropdownMenuItem(
                            text = { Text("${c.emoji} ${c.name}") },
                            onClick = {
                                onCategorySelected(c.id)
                                showCategoryMenu = false
                            }
                        )
                    }
                }
            }
        }

        Text(
            text = "${if (isIncome) "+" else "-"}${FormatUtils.formatAmount(item.amount, currency)}",
            color = if (isIncome) IncomeGreen else ExpenseRed,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp
        )
    }
}
