package com.homebudget.app

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import com.homebudget.app.model.Transaction
import com.homebudget.app.ui.dialogs.AddEditTransactionSheet
import com.homebudget.app.ui.dialogs.ImportCsvDialog
import com.homebudget.app.ui.dialogs.JsonExportDialog
import com.homebudget.app.ui.dialogs.JsonImportDialog
import com.homebudget.app.ui.dialogs.RecurringExpensesSheet
import com.homebudget.app.ui.screens.HistoryScreen
import com.homebudget.app.ui.screens.HomeScreen
import com.homebudget.app.ui.screens.SettingsScreen
import com.homebudget.app.ui.screens.TasksScreen
import com.homebudget.app.ui.screens.VoiceConversationScreen
import com.homebudget.app.ui.theme.HomeBudgetTheme
import com.homebudget.app.ui.theme.PrimaryGreen
import com.homebudget.app.viewmodel.HomeBudgetViewModel
import kotlinx.coroutines.launch

sealed class NavTab(val route: String, val title: String, val icon: ImageVector) {
    object Home : NavTab("home", "Home", Icons.Default.Home)
    object Voice : NavTab("voice", "AI Voice", Icons.Default.Mic)
    object Tasks : NavTab("tasks", "Tasks", Icons.Default.Checklist)
    object History : NavTab("history", "History", Icons.Default.History)
    object Settings : NavTab("settings", "Settings", Icons.Default.Settings)
}

class MainActivity : ComponentActivity() {

    private val viewModel: HomeBudgetViewModel by viewModels()

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            HomeBudgetTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    MainApp(viewModel = viewModel)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainApp(viewModel: HomeBudgetViewModel) {
    val context = LocalContext.current
    var currentTab by remember { mutableStateOf<NavTab>(NavTab.Home) }

    val transactions by viewModel.transactions.collectAsState()
    val tasks by viewModel.tasks.collectAsState()
    val recurringRules by viewModel.recurringRules.collectAsState()
    val settings by viewModel.settings.collectAsState()

    val importItems by viewModel.importItems.collectAsState()
    val importSignFlip by viewModel.importSignFlip.collectAsState()
    val importMode by viewModel.importMode.collectAsState()

    // Sheet and Dialog states
    var showTransactionSheet by remember { mutableStateOf(false) }
    var editingTransaction by remember { mutableStateOf<Transaction?>(null) }
    var showRecurringSheet by remember { mutableStateOf(false) }
    var showImportCsvDialog by remember { mutableStateOf(false) }
    var showExportJsonDialog by remember { mutableStateOf(false) }
    var showImportJsonDialog by remember { mutableStateOf(false) }
    var exportJsonString by remember { mutableStateOf("") }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val recurringSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "💰 Home Budget",
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = PrimaryGreen)
            )
        },
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surface
            ) {
                val tabs = listOf(NavTab.Home, NavTab.Voice, NavTab.Tasks, NavTab.History, NavTab.Settings)
                tabs.forEach { tab ->
                    NavigationBarItem(
                        selected = currentTab == tab,
                        onClick = { currentTab = tab },
                        icon = { Icon(tab.icon, contentDescription = tab.title) },
                        label = { Text(tab.title) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = PrimaryGreen,
                            selectedTextColor = PrimaryGreen
                        ),
                        modifier = Modifier.testTag("nav_tab_${tab.route}")
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (currentTab) {
                NavTab.Home -> HomeScreen(
                    transactions = transactions,
                    recurringRules = recurringRules,
                    settings = settings,
                    onAddClick = {
                        editingTransaction = null
                        showTransactionSheet = true
                    },
                    onEditTransaction = { tx ->
                        editingTransaction = tx
                        showTransactionSheet = true
                    }
                )

                NavTab.Voice -> VoiceConversationScreen(
                    transactions = transactions,
                    settings = settings
                )

                NavTab.Tasks -> TasksScreen(
                    tasks = tasks,
                    onAddTask = { text -> viewModel.addTask(text) },
                    onToggleTask = { id -> viewModel.toggleTask(id) },
                    onDeleteTask = { id -> viewModel.deleteTask(id) }
                )

                NavTab.History -> HistoryScreen(
                    transactions = transactions,
                    settings = settings,
                    onEditTransaction = { tx ->
                        editingTransaction = tx
                        showTransactionSheet = true
                    }
                )

                NavTab.Settings -> SettingsScreen(
                    settings = settings,
                    recurringRules = recurringRules,
                    transactionCount = transactions.size,
                    onSetCurrency = { curr -> viewModel.setCurrency(curr) },
                    onSetGoal = { goal -> viewModel.setSavingsGoal(goal) },
                    onOpenRecurringSheet = { showRecurringSheet = true },
                    onOpenImportCsvDialog = { showImportCsvDialog = true },
                    onExportBackup = {
                        exportJsonString = viewModel.exportBackupJson()
                        showExportJsonDialog = true
                    },
                    onImportBackup = { showImportJsonDialog = true },
                    onClearAllData = {
                        viewModel.clearAllData()
                        Toast.makeText(context, "All data deleted", Toast.LENGTH_SHORT).show()
                    }
                )
            }
        }
    }

    // Add / Edit Transaction Sheet
    if (showTransactionSheet) {
        AddEditTransactionSheet(
            editingTransaction = editingTransaction,
            sheetState = sheetState,
            onDismiss = {
                scope.launch { sheetState.hide() }.invokeOnCompletion {
                    showTransactionSheet = false
                }
            },
            onSave = { id, type, amount, category, date, note, repeatOption ->
                viewModel.saveTransaction(id, type, amount, category, date, note, repeatOption)
                Toast.makeText(
                    context,
                    if (id != null) "Transaction updated" else "Transaction saved",
                    Toast.LENGTH_SHORT
                ).show()
            },
            onDelete = { id ->
                viewModel.deleteTransaction(id)
                Toast.makeText(context, "Transaction deleted", Toast.LENGTH_SHORT).show()
            }
        )
    }

    // Recurring Expenses Sheet
    if (showRecurringSheet) {
        RecurringExpensesSheet(
            rules = recurringRules,
            currency = settings.currency,
            sheetState = recurringSheetState,
            onDismiss = {
                scope.launch { recurringSheetState.hide() }.invokeOnCompletion {
                    showRecurringSheet = false
                }
            },
            onToggleRule = { id -> viewModel.toggleRuleActive(id) },
            onDeleteRule = { id ->
                viewModel.deleteRule(id)
                Toast.makeText(context, "Recurring rule deleted", Toast.LENGTH_SHORT).show()
            }
        )
    }

    // Import Bank / Credit Card Statement (PDF, CSV, JSON) Dialog
    if (showImportCsvDialog) {
        ImportCsvDialog(
            importItems = importItems,
            importSignFlip = importSignFlip,
            importMode = importMode,
            currency = settings.currency,
            onParseText = { text -> viewModel.prepareCsvImport(text) },
            onParseFileUri = { uri -> viewModel.prepareFileUriImport(context, uri) },
            onToggleSignFlip = { flip -> viewModel.toggleImportSignFlip(flip) },
            onToggleItemInclude = { idx, inc -> viewModel.toggleImportItemInclude(idx, inc) },
            onUpdateItemCategory = { idx, cat -> viewModel.updateImportItemCategory(idx, cat) },
            onConfirmImport = {
                val count = viewModel.confirmCsvImport()
                Toast.makeText(context, "Imported $count transactions", Toast.LENGTH_SHORT).show()
                showImportCsvDialog = false
            },
            onDismiss = { showImportCsvDialog = false }
        )
    }

    // Export JSON Dialog
    if (showExportJsonDialog) {
        JsonExportDialog(
            jsonText = exportJsonString,
            onDismiss = { showExportJsonDialog = false }
        )
    }

    // Import JSON Dialog
    if (showImportJsonDialog) {
        JsonImportDialog(
            onRestoreJson = { json ->
                val result = viewModel.restoreBackupJson(json)
                if (result.first) {
                    Toast.makeText(context, result.second, Toast.LENGTH_SHORT).show()
                }
                result
            },
            onDismiss = { showImportJsonDialog = false }
        )
    }
}
