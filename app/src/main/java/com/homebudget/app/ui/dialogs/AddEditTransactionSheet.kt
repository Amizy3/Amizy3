package com.homebudget.app.ui.dialogs

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SheetState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.homebudget.app.model.CategoryData
import com.homebudget.app.model.Transaction
import com.homebudget.app.ui.theme.ExpenseRed
import com.homebudget.app.ui.theme.IncomeGreen
import com.homebudget.app.ui.theme.PrimaryGreen
import com.homebudget.app.util.FormatUtils
import com.homebudget.app.util.VoiceParser

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddEditTransactionSheet(
    editingTransaction: Transaction?,
    sheetState: SheetState,
    onDismiss: () -> Unit,
    onSave: (id: String?, type: String, amount: Double, category: String, date: String, note: String, repeatOption: String) -> Unit,
    onDelete: (id: String) -> Unit
) {
    var type by remember(editingTransaction) { mutableStateOf(editingTransaction?.type ?: "expense") }
    var amountText by remember(editingTransaction) { mutableStateOf(editingTransaction?.let { if (it.amount > 0) it.amount.toString() else "" } ?: "") }
    var selectedCategory by remember(editingTransaction, type) {
        mutableStateOf(
            editingTransaction?.category
                ?: if (type == "income") CategoryData.INCOME_CATEGORIES.first().id else CategoryData.EXPENSE_CATEGORIES.first().id
        )
    }
    var dateText by remember(editingTransaction) { mutableStateOf(editingTransaction?.date ?: FormatUtils.todayISO()) }
    var repeatOption by remember(editingTransaction) { mutableStateOf("none") }
    var noteText by remember(editingTransaction) { mutableStateOf(editingTransaction?.note ?: "") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var voicePromptMessage by remember { mutableStateOf<String?>(null) }
    var showManualVoiceDialog by remember { mutableStateOf(false) }
    var manualVoiceInput by remember { mutableStateOf("") }

    val applyParsedVoice: (String) -> Unit = { rawSpoken ->
        val parsed = VoiceParser.parse(rawSpoken)
        type = parsed.type
        if (parsed.amount != null) {
            amountText = parsed.amount.toString()
            errorMessage = null
        }
        selectedCategory = parsed.category
        if (parsed.note.isNotBlank()) {
            noteText = parsed.note
        }
        val catObj = CategoryData.getCategory(parsed.category)
        val amtStr = parsed.amount?.let { "$it" } ?: "(not detected)"
        voicePromptMessage = "Heard: \"$rawSpoken\"\n→ ${parsed.type.uppercase()} $amtStr, ${catObj.emoji} ${catObj.name}"
    }

    val speechLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spokenData = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            val spokenText = spokenData?.firstOrNull()
            if (!spokenText.isNullOrBlank()) {
                applyParsedVoice(spokenText)
            }
        }
    }

    val categories = if (type == "income") CategoryData.INCOME_CATEGORIES else CategoryData.EXPENSE_CATEGORIES

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 10.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (editingTransaction != null) "Edit Transaction" else "Add Transaction",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                )

                // Voice input shortcut icon button
                IconButton(
                    onClick = {
                        try {
                            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                putExtra(RecognizerIntent.EXTRA_PROMPT, "Say e.g. 'Spent $25 on groceries'")
                            }
                            speechLauncher.launch(intent)
                        } catch (e: ActivityNotFoundException) {
                            showManualVoiceDialog = true
                        }
                    },
                    modifier = Modifier.testTag("voice_mic_icon_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.Mic,
                        contentDescription = "Voice Input",
                        tint = PrimaryGreen
                    )
                }
            }

            // Voice Input Banner
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        try {
                            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                putExtra(RecognizerIntent.EXTRA_PROMPT, "Say e.g. 'Spent $25 on groceries'")
                            }
                            speechLauncher.launch(intent)
                        } catch (e: ActivityNotFoundException) {
                            showManualVoiceDialog = true
                        }
                    }
                    .testTag("voice_input_banner")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Mic,
                        contentDescription = "Voice Input",
                        tint = PrimaryGreen,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Fill by Voice",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Tap to speak (e.g. 'Spent $25 on groceries')",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                        )
                    }
                }
            }

            if (voicePromptMessage != null) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = PrimaryGreen.copy(alpha = 0.12f)),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = voicePromptMessage!!,
                            fontSize = 12.sp,
                            color = PrimaryGreen,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = { voicePromptMessage = null },
                            modifier = Modifier.size(24.dp)
                        ) {
                            Text("✕", fontSize = 12.sp, color = PrimaryGreen, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // Type Segmented Button
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = type == "expense",
                    onClick = {
                        type = "expense"
                        selectedCategory = CategoryData.EXPENSE_CATEGORIES.first().id
                    },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                    modifier = Modifier.testTag("type_btn_expense")
                ) {
                    Text("Expense")
                }
                SegmentedButton(
                    selected = type == "income",
                    onClick = {
                        type = "income"
                        selectedCategory = CategoryData.INCOME_CATEGORIES.first().id
                    },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                    modifier = Modifier.testTag("type_btn_income")
                ) {
                    Text("Income")
                }
            }

            // Amount Input
            OutlinedTextField(
                value = amountText,
                onValueChange = { amountText = it; errorMessage = null },
                label = { Text("Amount") },
                placeholder = { Text("0.00") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                isError = errorMessage != null,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("form_amount_input")
            )

            if (errorMessage != null) {
                Text(
                    text = errorMessage!!,
                    color = ExpenseRed,
                    fontSize = 12.sp
                )
            }

            // Category Picker Grid
            Text("Category", style = MaterialTheme.typography.labelLarge)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                categories.forEach { cat ->
                    val isSelected = selectedCategory == cat.id
                    val bgColor = if (isSelected) PrimaryGreen else MaterialTheme.colorScheme.surface
                    val textColor = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(bgColor)
                            .border(
                                width = 1.dp,
                                color = if (isSelected) PrimaryGreen else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.2f),
                                shape = RoundedCornerShape(8.dp)
                            )
                            .clickable { selectedCategory = cat.id }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                            .testTag("cat_pick_${cat.id}")
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(cat.emoji, fontSize = 16.sp)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(cat.name, color = textColor, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }

            // Date Input
            OutlinedTextField(
                value = dateText,
                onValueChange = { dateText = it },
                label = { Text("Date (YYYY-MM-DD)") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("form_date_input")
            )

            // Repeat Toggle (only when adding new transaction)
            if (editingTransaction == null) {
                Text("Repeat", style = MaterialTheme.typography.labelLarge)
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    val options = listOf("none" to "None", "weekly" to "Weekly", "monthly" to "Monthly")
                    options.forEachIndexed { index, (key, label) ->
                        SegmentedButton(
                            selected = repeatOption == key,
                            onClick = { repeatOption = key },
                            shape = SegmentedButtonDefaults.itemShape(index = index, count = 3)
                        ) {
                            Text(label)
                        }
                    }
                }
            }

            // Note Input
            OutlinedTextField(
                value = noteText,
                onValueChange = { if (it.length <= 80) noteText = it },
                label = { Text("Note (optional)") },
                placeholder = { Text("e.g. weekly groceries") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("form_note_input")
            )

            // Sheet Actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Cancel")
                }

                Button(
                    onClick = {
                        val amt = amountText.toDoubleOrNull()
                        if (amt == null || amt <= 0) {
                            errorMessage = "Please enter a valid amount"
                        } else {
                            onSave(
                                editingTransaction?.id,
                                type,
                                amt,
                                selectedCategory,
                                dateText.ifBlank { FormatUtils.todayISO() },
                                noteText.trim(),
                                repeatOption
                            )
                            onDismiss()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryGreen),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("form_save_btn")
                ) {
                    Text("Save", color = Color.White)
                }
            }

            if (editingTransaction != null) {
                Button(
                    onClick = {
                        onDelete(editingTransaction.id)
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ExpenseRed),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("form_delete_btn")
                ) {
                    Text("Delete", color = Color.White)
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    if (showManualVoiceDialog) {
        AlertDialog(
            onDismissRequest = { showManualVoiceDialog = false },
            title = { Text("Speech to Text Input", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Speech recognition service unavailable on this environment. Type or test a spoken phrase below to test voice parsing:",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = manualVoiceInput,
                        onValueChange = { manualVoiceInput = it },
                        placeholder = { Text("e.g. Spent 25 dollars on groceries") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("manual_voice_input_field")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (manualVoiceInput.isNotBlank()) {
                            applyParsedVoice(manualVoiceInput)
                            manualVoiceInput = ""
                            showManualVoiceDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryGreen)
                ) {
                    Text("Parse & Fill", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showManualVoiceDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}
