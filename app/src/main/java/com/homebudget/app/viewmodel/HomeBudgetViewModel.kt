package com.homebudget.app.viewmodel

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.homebudget.app.data.AppDatabase
import com.homebudget.app.model.AppSettings
import com.homebudget.app.model.RecurringRule
import com.homebudget.app.model.Task
import com.homebudget.app.model.Transaction
import com.homebudget.app.util.CsvParser
import com.homebudget.app.util.FormatUtils
import com.homebudget.app.util.ImportItem
import com.homebudget.app.util.ParsedCsvRow
import com.homebudget.app.util.RecurringEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

class HomeBudgetViewModel(application: Application) : AndroidViewModel(application) {

    private val db = AppDatabase.getDatabase(application)
    private val txDao = db.transactionDao()
    private val taskDao = db.taskDao()
    private val ruleDao = db.recurringRuleDao()

    private val prefs = application.getSharedPreferences("hb_settings", Context.MODE_PRIVATE)

    private val _transactions = MutableStateFlow<List<Transaction>>(emptyList())
    val transactions: StateFlow<List<Transaction>> = _transactions.asStateFlow()

    private val _tasks = MutableStateFlow<List<Task>>(emptyList())
    val tasks: StateFlow<List<Task>> = _tasks.asStateFlow()

    private val _recurringRules = MutableStateFlow<List<RecurringRule>>(emptyList())
    val recurringRules: StateFlow<List<RecurringRule>> = _recurringRules.asStateFlow()

    private val _settings = MutableStateFlow(
        AppSettings(
            currency = prefs.getString("currency", "USD") ?: "USD",
            goal = prefs.getFloat("goal", 0f).toDouble()
        )
    )
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    // Import CSV State
    private val _importRaw = MutableStateFlow<List<ParsedCsvRow>>(emptyList())
    private val _importMode = MutableStateFlow("single")
    private val _importSignFlip = MutableStateFlow(false)
    private val _importItems = MutableStateFlow<List<ImportItem>>(emptyList())
    val importItems: StateFlow<List<ImportItem>> = _importItems.asStateFlow()
    val importSignFlip: StateFlow<Boolean> = _importSignFlip.asStateFlow()
    val importMode: StateFlow<String> = _importMode.asStateFlow()

    init {
        viewModelScope.launch {
            txDao.getAllTransactions().collectLatest { list ->
                _transactions.value = list
            }
        }
        viewModelScope.launch {
            taskDao.getAllTasks().collectLatest { list ->
                _tasks.value = list
            }
        }
        viewModelScope.launch {
            ruleDao.getAllRules().collectLatest { list ->
                _recurringRules.value = list
                checkRecurringRules(list)
            }
        }
    }

    private fun checkRecurringRules(rules: List<RecurringRule>) {
        viewModelScope.launch {
            RecurringEngine.runRecurringEngine(rules) { newTxs, updatedRules ->
                viewModelScope.launch {
                    txDao.insertAll(newTxs)
                    ruleDao.insertAll(updatedRules)
                }
            }
        }
    }

    fun setCurrency(currency: String) {
        prefs.edit().putString("currency", currency).apply()
        _settings.value = _settings.value.copy(currency = currency)
    }

    fun setSavingsGoal(goal: Double) {
        prefs.edit().putFloat("goal", goal.toFloat()).apply()
        _settings.value = _settings.value.copy(goal = goal)
    }

    fun saveTransaction(
        id: String?,
        type: String,
        amount: Double,
        category: String,
        date: String,
        note: String,
        repeatOption: String
    ) {
        viewModelScope.launch {
            if (id != null) {
                val existing = _transactions.value.find { it.id == id }
                if (existing != null) {
                    val updated = existing.copy(
                        type = type,
                        amount = amount,
                        category = category,
                        date = date,
                        note = note
                    )
                    txDao.updateTransaction(updated)
                }
            } else {
                val newId = FormatUtils.generateUid()
                var recurringId: String? = null

                if (repeatOption != "none") {
                    val ruleId = FormatUtils.generateUid()
                    val dayOfMonth = date.split("-").getOrNull(2)?.toIntOrNull() ?: 1
                    val rule = RecurringRule(
                        id = ruleId,
                        type = type,
                        amount = amount,
                        category = category,
                        note = note,
                        frequency = repeatOption,
                        dayOfMonth = dayOfMonth,
                        weekday = 0,
                        startDate = date,
                        active = true,
                        lastRun = date
                    )
                    ruleDao.insertRule(rule)
                    recurringId = ruleId
                }

                val newTx = Transaction(
                    id = newId,
                    type = type,
                    amount = amount,
                    category = category,
                    date = date,
                    note = note,
                    createdAt = System.currentTimeMillis(),
                    recurringId = recurringId
                )
                txDao.insertTransaction(newTx)
            }
        }
    }

    fun deleteTransaction(id: String) {
        viewModelScope.launch {
            txDao.deleteById(id)
        }
    }

    fun addTask(text: String) {
        if (text.isBlank()) return
        viewModelScope.launch {
            val task = Task(
                id = FormatUtils.generateUid(),
                text = text.trim()
            )
            taskDao.insertTask(task)
        }
    }

    fun toggleTask(id: String) {
        viewModelScope.launch {
            val task = _tasks.value.find { it.id == id } ?: return@launch
            taskDao.updateTask(task.copy(done = !task.done))
        }
    }

    fun deleteTask(id: String) {
        viewModelScope.launch {
            taskDao.deleteById(id)
        }
    }

    fun toggleRuleActive(id: String) {
        viewModelScope.launch {
            val rule = _recurringRules.value.find { it.id == id } ?: return@launch
            ruleDao.updateRule(rule.copy(active = !rule.active))
        }
    }

    fun deleteRule(id: String) {
        viewModelScope.launch {
            ruleDao.deleteById(id)
        }
    }

    fun prepareCsvImport(statementText: String): String? {
        val (parsed, error) = com.homebudget.app.util.StatementImportParser.parseStatementText(statementText)
        if (error != null) return error
        if (parsed.isEmpty()) return "No valid transactions found in statement."

        _importRaw.value = parsed
        _importMode.value = parsed[0].mode
        _importSignFlip.value = false
        rebuildImportItems()
        return null
    }

    suspend fun prepareFileUriImport(context: Context, uri: android.net.Uri): String? {
        val mimeType = context.contentResolver.getType(uri)?.lowercase() ?: ""
        val uriStr = uri.toString().lowercase()

        // Check if file is PDF
        if (mimeType.contains("pdf") || uriStr.endsWith(".pdf")) {
            return preparePdfImport(context, uri)
        }

        // Otherwise read text content (CSV, JSON, TXT)
        return kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            try {
                val inputStream = context.contentResolver.openInputStream(uri)
                    ?: return@withContext "Could not read selected file."
                val text = inputStream.bufferedReader().use { it.readText() }
                if (text.isBlank()) return@withContext "Selected file is empty."
                prepareCsvImport(text)
            } catch (e: Exception) {
                "Error reading file: ${e.message}"
            }
        }
    }

    suspend fun preparePdfImport(context: Context, uri: android.net.Uri): String? {
        val (parsed, error) = com.homebudget.app.util.PdfStatementParser.parsePdfUri(context, uri)
        if (error != null) return error
        if (parsed.isEmpty()) return "No valid transactions detected in PDF file."

        _importRaw.value = parsed
        _importMode.value = parsed[0].mode
        _importSignFlip.value = false
        rebuildImportItems()
        return null
    }

    fun preparePdfTextImport(pdfText: String): String? {
        val (parsed, error) = com.homebudget.app.util.StatementImportParser.parseStatementText(pdfText)
        if (error != null) return error
        if (parsed.isEmpty()) return "Could not detect valid transaction lines from text."

        _importRaw.value = parsed
        _importMode.value = parsed[0].mode
        _importSignFlip.value = false
        rebuildImportItems()
        return null
    }

    fun toggleImportSignFlip(flip: Boolean) {
        _importSignFlip.value = flip
        rebuildImportItems()
    }

    private fun rebuildImportItems() {
        val existingKeys = _transactions.value.mapNotNull { it.importKey }.toSet()
        val items = CsvParser.buildImportRows(_importRaw.value, _importSignFlip.value, existingKeys)
        _importItems.value = items
    }

    fun toggleImportItemInclude(index: Int, include: Boolean) {
        val list = _importItems.value.toMutableList()
        if (index in list.indices) {
            list[index] = list[index].copy(include = include)
            _importItems.value = list
        }
    }

    fun updateImportItemCategory(index: Int, category: String) {
        val list = _importItems.value.toMutableList()
        if (index in list.indices) {
            list[index] = list[index].copy(category = category)
            _importItems.value = list
        }
    }

    fun confirmCsvImport(): Int {
        val toImport = _importItems.value.filter { it.include }
        if (toImport.isEmpty()) return 0

        val newTxs = toImport.map { item ->
            Transaction(
                id = FormatUtils.generateUid(),
                type = item.type,
                amount = item.amount,
                category = item.category,
                date = item.date,
                note = item.description.take(120),
                createdAt = System.currentTimeMillis(),
                importKey = item.importKey
            )
        }

        viewModelScope.launch {
            txDao.insertAll(newTxs)
        }
        return newTxs.size
    }

    fun exportBackupJson(): String {
        val obj = JSONObject()
        obj.put("exportedAt", FormatUtils.todayISO())

        val setObj = JSONObject()
        setObj.put("currency", _settings.value.currency)
        setObj.put("goal", _settings.value.goal)
        obj.put("settings", setObj)

        val txArr = JSONArray()
        for (t in _transactions.value) {
            val tObj = JSONObject()
            tObj.put("id", t.id)
            tObj.put("type", t.type)
            tObj.put("amount", t.amount)
            tObj.put("category", t.category)
            tObj.put("date", t.date)
            tObj.put("note", t.note)
            tObj.put("createdAt", t.createdAt)
            if (t.recurringId != null) tObj.put("recurringId", t.recurringId)
            if (t.importKey != null) tObj.put("importKey", t.importKey)
            txArr.put(tObj)
        }
        obj.put("transactions", txArr)

        val recArr = JSONArray()
        for (r in _recurringRules.value) {
            val rObj = JSONObject()
            rObj.put("id", r.id)
            rObj.put("type", r.type)
            rObj.put("amount", r.amount)
            rObj.put("category", r.category)
            rObj.put("note", r.note)
            rObj.put("frequency", r.frequency)
            rObj.put("dayOfMonth", r.dayOfMonth)
            rObj.put("weekday", r.weekday)
            rObj.put("startDate", r.startDate)
            rObj.put("active", r.active)
            rObj.put("lastRun", r.lastRun)
            recArr.put(rObj)
        }
        obj.put("recurring", recArr)

        return obj.toString(2)
    }

    fun restoreBackupJson(jsonStr: String): Pair<Boolean, String> {
        return try {
            val root = JSONObject(jsonStr)
            val txArr = root.optJSONArray("transactions") ?: return Pair(false, "Invalid format: missing transactions array.")

            val newTxs = mutableListOf<Transaction>()
            for (i in 0 until txArr.length()) {
                val o = txArr.getJSONObject(i)
                newTxs.add(
                    Transaction(
                        id = o.optString("id", FormatUtils.generateUid()),
                        type = o.optString("type", "expense"),
                        amount = o.optDouble("amount", 0.0),
                        category = o.optString("category", "other_exp"),
                        date = o.optString("date", FormatUtils.todayISO()),
                        note = o.optString("note", ""),
                        createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                        recurringId = if (o.has("recurringId")) o.getString("recurringId") else null,
                        importKey = if (o.has("importKey")) o.getString("importKey") else null
                    )
                )
            }

            val newRules = mutableListOf<RecurringRule>()
            val recArr = root.optJSONArray("recurring")
            if (recArr != null) {
                for (i in 0 until recArr.length()) {
                    val o = recArr.getJSONObject(i)
                    newRules.add(
                        RecurringRule(
                            id = o.optString("id", FormatUtils.generateUid()),
                            type = o.optString("type", "expense"),
                            amount = o.optDouble("amount", 0.0),
                            category = o.optString("category", "other_exp"),
                            note = o.optString("note", ""),
                            frequency = o.optString("frequency", "monthly"),
                            dayOfMonth = o.optInt("dayOfMonth", 1),
                            weekday = o.optInt("weekday", 0),
                            startDate = o.optString("startDate", FormatUtils.todayISO()),
                            active = o.optBoolean("active", true),
                            lastRun = o.optString("lastRun", FormatUtils.todayISO())
                        )
                    )
                }
            }

            val setObj = root.optJSONObject("settings")
            if (setObj != null) {
                val curr = setObj.optString("currency", "USD")
                val g = setObj.optDouble("goal", 0.0)
                setCurrency(curr)
                setSavingsGoal(g)
            }

            viewModelScope.launch {
                txDao.deleteAll()
                ruleDao.deleteAll()
                txDao.insertAll(newTxs)
                ruleDao.insertAll(newRules)
            }
            Pair(true, "Successfully restored ${newTxs.size} transactions.")
        } catch (e: Exception) {
            Pair(false, "Failed to parse JSON backup: ${e.message}")
        }
    }

    fun clearAllData() {
        viewModelScope.launch {
            txDao.deleteAll()
            taskDao.deleteAll()
            ruleDao.deleteAll()
        }
    }
}
