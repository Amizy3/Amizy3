package com.homebudget.app.service

import com.homebudget.app.BuildConfig
import com.homebudget.app.model.AppSettings
import com.homebudget.app.model.Transaction
import com.homebudget.app.util.FormatUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

data class ConversationMessage(
    val id: String = UUID.randomUUID().toString(),
    val sender: String, // "user" or "ai"
    val text: String,
    val timestamp: Long = System.currentTimeMillis()
)

object GeminiLiveService {

    private const val LIVE_MODEL = "gemini-3.1-flash-live-preview"
    private const val FALLBACK_MODEL = "gemini-3.5-flash"

    suspend fun sendMessage(
        userMessage: String,
        history: List<ConversationMessage>,
        transactions: List<Transaction>,
        settings: AppSettings
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val apiKey = BuildConfig.GEMINI_API_KEY
            if (apiKey.isBlank()) {
                val fallbackResponse = generateLocalSmartResponse(userMessage, transactions, settings)
                return@withContext Result.success(fallbackResponse)
            }

            // Build context summary
            val currentMonth = FormatUtils.todayISO().substring(0, 7)
            val monthTxs = transactions.filter { it.date.startsWith(currentMonth) }
            val totalIncome = monthTxs.filter { it.type == "income" }.sumOf { it.amount }
            val totalExpense = monthTxs.filter { it.type == "expense" }.sumOf { it.amount }
            val netSavings = totalIncome - totalExpense

            val categoryBreakdown = monthTxs
                .filter { it.type == "expense" }
                .groupBy { it.category }
                .mapValues { it.value.sumOf { tx -> tx.amount } }
                .entries.sortedByDescending { it.value }
                .take(5)
                .joinToString("; ") { "${it.key}: ${FormatUtils.formatAmount(it.value, settings.currency)}" }

            val systemInstructionText = """
                You are Home Budget Voice AI, an intelligent personal financial advisor speaking to the user in real-time.
                User's Preferred Currency: ${settings.currency}
                User's Monthly Savings Goal: ${FormatUtils.formatAmount(settings.goal, settings.currency)}
                Current Month ($currentMonth) Financial Summary:
                - Total Income: ${FormatUtils.formatAmount(totalIncome, settings.currency)}
                - Total Expenses: ${FormatUtils.formatAmount(totalExpense, settings.currency)}
                - Net Savings: ${FormatUtils.formatAmount(netSavings, settings.currency)}
                - Top Expense Categories: $categoryBreakdown
                - Total Transactions Recorded: ${transactions.size}

                Be friendly, concise, direct, encouraging, and provide helpful budget advice. Keep your responses conversational and under 3-4 sentences so it's pleasant for voice output.
            """.trimIndent()

            // Call model gemini-3.1-flash-live-preview
            val responseText = tryCallModel(LIVE_MODEL, apiKey, userMessage, history, systemInstructionText)
                ?: tryCallModel(FALLBACK_MODEL, apiKey, userMessage, history, systemInstructionText)
                ?: generateLocalSmartResponse(userMessage, transactions, settings)

            Result.success(responseText)
        } catch (e: Exception) {
            val localAns = generateLocalSmartResponse(userMessage, transactions, settings)
            Result.success(localAns)
        }
    }

    private fun tryCallModel(
        modelName: String,
        apiKey: String,
        userMessage: String,
        history: List<ConversationMessage>,
        systemInstructionText: String
    ): String? {
        return try {
            val urlString = "https://generativelanguage.googleapis.com/v1beta/models/$modelName:generateContent?key=$apiKey"
            val url = URL(urlString)
            val connection = url.openConnection() as HttpURLConnection
            connection.requestMethod = "POST"
            connection.setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            connection.doOutput = true
            connection.connectTimeout = 20000
            connection.readTimeout = 20000

            val contentsArray = JSONArray()

            // Include recent history
            history.takeLast(6).forEach { msg ->
                val role = if (msg.sender == "user") "user" else "model"
                val turn = JSONObject().apply {
                    put("role", role)
                    put("parts", JSONArray().put(JSONObject().put("text", msg.text)))
                }
                contentsArray.put(turn)
            }

            // Append current user message
            contentsArray.put(JSONObject().apply {
                put("role", "user")
                put("parts", JSONArray().put(JSONObject().put("text", userMessage)))
            })

            val requestJson = JSONObject().apply {
                put("contents", contentsArray)
                put("systemInstruction", JSONObject().apply {
                    put("parts", JSONArray().put(JSONObject().put("text", systemInstructionText)))
                })
                put("generationConfig", JSONObject().apply {
                    put("temperature", 0.7)
                })
            }

            OutputStreamWriter(connection.outputStream, "UTF-8").use { writer ->
                writer.write(requestJson.toString())
                writer.flush()
            }

            if (connection.responseCode == 200) {
                BufferedReader(InputStreamReader(connection.inputStream, "UTF-8")).use { reader ->
                    val responseStr = reader.readText()
                    val jsonResponse = JSONObject(responseStr)
                    val candidates = jsonResponse.optJSONArray("candidates")
                    if (candidates != null && candidates.length() > 0) {
                        val firstCandidate = candidates.getJSONObject(0)
                        val content = firstCandidate.optJSONObject("content")
                        val parts = content?.optJSONArray("parts")
                        if (parts != null && parts.length() > 0) {
                            return parts.getJSONObject(0).optString("text", null)
                        }
                    }
                }
            }
            null
        } catch (e: Exception) {
            null
        }
    }

    private fun generateLocalSmartResponse(
        input: String,
        transactions: List<Transaction>,
        settings: AppSettings
    ): String {
        val q = input.lowercase()
        val currentMonth = FormatUtils.todayISO().substring(0, 7)
        val monthTxs = transactions.filter { it.date.startsWith(currentMonth) }
        val income = monthTxs.filter { it.type == "income" }.sumOf { it.amount }
        val expense = monthTxs.filter { it.type == "expense" }.sumOf { it.amount }
        val net = income - expense

        return when {
            q.contains("budget") || q.contains("summary") || q.contains("looking") || q.contains("status") -> {
                "For ${FormatUtils.monthLabel(currentMonth)}, you've earned ${FormatUtils.formatAmount(income, settings.currency)} and spent ${FormatUtils.formatAmount(expense, settings.currency)}, leaving a net savings of ${FormatUtils.formatAmount(net, settings.currency)}."
            }
            q.contains("savings") || q.contains("goal") -> {
                val percent = if (settings.goal > 0) ((net / settings.goal) * 100).toInt().coerceIn(0, 100) else 0
                "Your current monthly savings goal is ${FormatUtils.formatAmount(settings.goal, settings.currency)}. You have saved ${FormatUtils.formatAmount(net.coerceAtLeast(0.0), settings.currency)} ($percent% of target)."
            }
            q.contains("expense") || q.contains("spent") || q.contains("category") -> {
                val topCat = monthTxs.filter { it.type == "expense" }
                    .groupBy { it.category }
                    .maxByOrNull { entry -> entry.value.sumOf { tx -> tx.amount } }
                if (topCat != null) {
                    val catName = topCat.key.replace("_", " ").replaceFirstChar { it.uppercase() }
                    val amt = topCat.value.sumOf { it.amount }
                    "Your top spending category this month is $catName at ${FormatUtils.formatAmount(amt, settings.currency)}."
                } else {
                    "You haven't recorded any expenses yet for this month!"
                }
            }
            else -> {
                "I'm connected to your live budget data! Your current net savings for ${FormatUtils.monthLabel(currentMonth)} is ${FormatUtils.formatAmount(net, settings.currency)}. Ask me about your expenses, savings goal, or category breakdowns!"
            }
        }
    }
}
