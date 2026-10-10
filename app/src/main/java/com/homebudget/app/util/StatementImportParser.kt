package com.homebudget.app.util

import com.homebudget.app.model.CategoryData
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.zip.Inflater

data class ParsedCsvRow(
    val date: String,
    val description: String,
    val signedAmount: Double,
    val mode: String // "single" or "dc"
)

data class ImportItem(
    val date: String,
    val description: String,
    val type: String, // "expense" or "income"
    val amount: Double,
    var category: String,
    val importKey: String,
    val isDuplicate: Boolean,
    var include: Boolean
)

object StatementImportParser {

    private val DATE_ALIASES = listOf(
        "date", "transaction date", "posted date", "trans date", "post date",
        "trans_date", "post_date", "booking date", "value date", "datum"
    )
    private val DESC_ALIASES = listOf(
        "description", "memo", "payee", "details", "merchant", "name",
        "narration", "particulars", "trans description", "transaction details",
        "item", "title", "concept"
    )
    private val AMOUNT_ALIASES = listOf(
        "amount", "transaction amount", "trans amount", "net amount", "total", "importe"
    )
    private val DEBIT_ALIASES = listOf(
        "debit", "withdrawal", "withdrawals", "money out", "payment", "spent", "charge", "charges"
    )
    private val CREDIT_ALIASES = listOf(
        "credit", "deposit", "deposits", "money in", "received"
    )

    private val EXPENSE_KEYWORDS = listOf(
        "groceries" to listOf("walmart", "kroger", "safeway", "whole foods", "trader joe", "aldi", "publix", "costco", "grocery", "supermarket", "target", "market", "bakers", "food lion", "h-e-b", "sprouts", "wegmans"),
        "housing" to listOf("rent", "mortgage", "hoa", "landlord", "apartment", "lease", "property"),
        "utilities" to listOf("electric", "water bill", "gas company", "pg&e", "con edison", "comcast", "xfinity", "internet", "utility", "verizon", "at&t", "t-mobile", "power", "energy", "spectrum", "sewer"),
        "transport" to listOf("uber", "lyft", "shell", "chevron", "exxon", "gas station", "parking", "transit", "metro", "fuel", "bp", "speedway", "wawa", "mobil", "citgo", "sunoco", "toll", "subway", "train"),
        "dining" to listOf("starbucks", "mcdonald", "chipotle", "restaurant", "doordash", "grubhub", "ubereats", "uber eats", "coffee", "pizza", "taco", "dunkin", "panera", "wendy", "burger", "cafe", "bakery", "bar", "sushi", "grill"),
        "health" to listOf("pharmacy", "cvs", "walgreens", "doctor", "dental", "clinic", "hospital", "gym", "fitness", "optometry", "carepass", "prescription", "med"),
        "shopping" to listOf("amazon", "ebay", "best buy", "macy", "nike", "clothing", "apple store", "zara", "nordstrom", "sephora", "tj maxx", "marshalls", "aliexpress", "etsy", "home depot", "lowes", "ikea"),
        "entertainment" to listOf("cinema", "amc", "movie", "ticket", "concert", "game", "nintendo", "playstation", "xbox", "steam", "bowling"),
        "subscriptions" to listOf("netflix", "spotify", "hulu", "disney+", "disney plus", "subscription", "apple.com/bill", "prime video", "youtube premium", "patreon", "sub", "cloud storage"),
        "debt" to listOf("credit card payment", "card payment", "loan payment", "student loan", "auto loan", "interest charge", "minimum payment"),
        "family" to listOf("daycare", "tuition", "school", "kindergarten", "baby", "pediatric")
    )

    private val INCOME_KEYWORDS = listOf(
        "salary" to listOf("payroll", "direct deposit", "salary", "wages", "paycheck", "employer", "stipend", "pay"),
        "freelance" to listOf("upwork", "fiverr", "invoice", "client", "stripe payout", "square inc", "consulting"),
        "refund" to listOf("refund", "reversal", "returned", "cashback", "cash back", "rebate"),
        "investment" to listOf("dividend", "interest earned", "interest payment", "yield", "brokerage", "capital gain", "robinhood transfer", "fidelity", "vanguard"),
        "gift" to listOf("gift", "zelle from", "venmo from", "cash app from", "transfer from")
    )

    /**
     * Parses text that could be JSON array, CSV with headers/without headers, or delimiter-separated text.
     */
    fun parseStatementText(rawText: String): Pair<List<ParsedCsvRow>, String?> {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty()) {
            return Pair(emptyList(), "Import text is empty. Please paste CSV, JSON, or statement content.")
        }

        // 1. Try parsing as JSON first
        if (trimmed.startsWith("[") || (trimmed.startsWith("{") && (trimmed.contains("\"transactions\"") || trimmed.contains("\"items\"") || trimmed.contains("\"data\"")))) {
            val jsonResult = parseJsonStatement(trimmed)
            if (jsonResult.first.isNotEmpty()) {
                return jsonResult
            }
        }

        // 2. Try parsing as CSV
        val csvResult = parseCsvStatement(trimmed)
        if (csvResult.first.isNotEmpty()) {
            return csvResult
        }

        // 3. Fallback: Line-by-line regex extractor (handles raw text copy-pastes from bank/credit card websites)
        val textResult = parseRawTextLines(trimmed)
        if (textResult.isNotEmpty()) {
            return Pair(textResult, null)
        }

        return Pair(emptyList(), csvResult.second ?: "Could not recognize statement format. Please ensure Date, Description, and Amount columns exist.")
    }

    /**
     * Parses JSON bank statement exports.
     * Supports formats like:
     * - [ { "date": "...", "description": "...", "amount": -25.0 } ]
     * - { "transactions": [ ... ] }
     * - { "items": [ ... ] }
     */
    fun parseJsonStatement(jsonStr: String): Pair<List<ParsedCsvRow>, String?> {
        val clean = jsonStr.trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
        val parsedRows = mutableListOf<ParsedCsvRow>()
        try {
            val jsonArray: JSONArray = when {
                clean.startsWith("[") -> JSONArray(clean)
                clean.startsWith("{") -> {
                    val root = JSONObject(clean)
                    root.optJSONArray("transactions")
                        ?: root.optJSONArray("items")
                        ?: root.optJSONArray("data")
                        ?: root.optJSONArray("records")
                        ?: return Pair(emptyList(), "JSON object does not contain a transactions array.")
                }
                else -> return Pair(emptyList(), "Invalid JSON format.")
            }

            for (i in 0 until jsonArray.length()) {
                val obj = jsonArray.optJSONObject(i) ?: continue

                // Check date
                val dateRaw = obj.optString("date")
                    .takeIf { it.isNotBlank() }
                    ?: obj.optString("transaction_date")
                    .takeIf { it.isNotBlank() }
                    ?: obj.optString("posted_date")
                    .takeIf { it.isNotBlank() }
                    ?: obj.optString("transDate")
                    .takeIf { it.isNotBlank() }
                    ?: ""

                val dateIso = parseDateFlexible(dateRaw) ?: continue

                // Check description
                val desc = obj.optString("description")
                    .takeIf { it.isNotBlank() }
                    ?: obj.optString("payee")
                    .takeIf { it.isNotBlank() }
                    ?: obj.optString("merchant")
                    .takeIf { it.isNotBlank() }
                    ?: obj.optString("name")
                    .takeIf { it.isNotBlank() }
                    ?: obj.optString("memo")
                    .takeIf { it.isNotBlank() }
                    ?: obj.optString("details")
                    .takeIf { it.isNotBlank() }
                    ?: "Transaction"

                // Check amount / debit / credit
                var signedAmt: Double? = null
                var mode = "single"

                if (obj.has("amount")) {
                    signedAmt = obj.optDouble("amount", Double.NaN).takeIf { !it.isNaN() }
                    // Also check if amount is a string e.g. "-$45.50"
                    if (signedAmt == null) {
                        signedAmt = parseAmount(obj.optString("amount"))
                    }
                }

                if (signedAmt == null && (obj.has("debit") || obj.has("credit"))) {
                    val debitVal = parseAmount(obj.optString("debit")) ?: obj.optDouble("debit", 0.0).takeIf { !it.isNaN() } ?: 0.0
                    val creditVal = parseAmount(obj.optString("credit")) ?: obj.optDouble("credit", 0.0).takeIf { !it.isNaN() } ?: 0.0
                    signedAmt = creditVal - Math.abs(debitVal)
                    mode = "dc"
                }

                // If type field is explicitly provided: type = "expense" or "income"
                val typeField = obj.optString("type", "").lowercase(Locale.ROOT)
                if (signedAmt != null && typeField.isNotEmpty()) {
                    if (typeField == "expense" || typeField == "debit") {
                        signedAmt = -Math.abs(signedAmt)
                    } else if (typeField == "income" || typeField == "credit") {
                        signedAmt = Math.abs(signedAmt)
                    }
                }

                if (signedAmt != null && signedAmt != 0.0) {
                    parsedRows.add(ParsedCsvRow(dateIso, desc.trim(), signedAmt, mode))
                }
            }

            if (parsedRows.isEmpty()) {
                return Pair(emptyList(), "JSON array contains no valid transactions.")
            }
            return Pair(parsedRows, null)
        } catch (e: Exception) {
            return Pair(emptyList(), "Failed to parse JSON: ${e.message}")
        }
    }

    /**
     * Splits CSV lines while respecting quotes and commas/semicolons/tabs.
     */
    fun parseCsvContent(text: String): List<List<String>> {
        // Detect primary delimiter: comma, semicolon, or tab
        val firstLine = text.lines().firstOrNull { it.isNotBlank() } ?: ""
        val delimiter = when {
            firstLine.count { it == '\t' } > 2 -> '\t'
            firstLine.count { it == ';' } > firstLine.count { it == ',' } && firstLine.count { it == ';' } > 1 -> ';'
            else -> ','
        }

        val rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val field = StringBuilder()
        var inQuotes = false
        var i = 0

        while (i < text.length) {
            val c = text[i]
            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < text.length && text[i + 1] == '"') {
                        field.append('"')
                        i++
                    } else {
                        inQuotes = false
                    }
                } else {
                    field.append(c)
                }
            } else {
                when (c) {
                    '"' -> inQuotes = true
                    delimiter -> {
                        row.add(field.toString())
                        field.clear()
                    }
                    '\n' -> {
                        row.add(field.toString())
                        rows.add(row)
                        row = mutableListOf()
                        field.clear()
                    }
                    '\r' -> { /* skip */ }
                    else -> field.append(c)
                }
            }
            i++
        }
        if (field.isNotEmpty() || row.isNotEmpty()) {
            row.add(field.toString())
            rows.add(row)
        }
        return rows.filter { r -> r.any { it.trim().isNotEmpty() } }
    }

    private fun findColumn(headers: List<String>, aliases: List<String>): Int {
        for (idx in headers.indices) {
            val h = headers[idx].lowercase(Locale.ROOT).trim()
            if (aliases.any { h == it || h.contains(it) }) return idx
        }
        return -1
    }

    fun parseAmount(str: String?): Double? {
        if (str.isNullOrBlank()) return null
        var s = str.trim().uppercase(Locale.ROOT)
        var neg = false
        if (s.startsWith("(") && s.endsWith(")")) {
            neg = true
            s = s.substring(1, s.length - 1)
        }
        if (s.contains("-") || s.contains("DR") || s.endsWith("D")) {
            neg = true
        }

        // Handle European 1.234,56 vs US 1,234.56
        var clean = s.replace(Regex("[^0-9.,]"), "")
        if (clean.contains(",") && clean.contains(".")) {
            if (clean.lastIndexOf(",") > clean.lastIndexOf(".")) {
                // e.g. 1.234,56 -> 1234.56
                clean = clean.replace(".", "").replace(",", ".")
            } else {
                // e.g. 1,234.56 -> 1234.56
                clean = clean.replace(",", "")
            }
        } else if (clean.contains(",") && !clean.contains(".")) {
            val commaIdx = clean.lastIndexOf(",")
            if (clean.length - 1 - commaIdx == 2) {
                // e.g. 12,50 -> 12.50
                clean = clean.replace(",", ".")
            } else {
                clean = clean.replace(",", "")
            }
        }

        if (clean.isEmpty()) return null
        val num = clean.toDoubleOrNull() ?: return null
        return if (neg) -Math.abs(num) else num
    }

    fun parseDateFlexible(str: String?): String? {
        if (str.isNullOrBlank()) return null
        val s = str.trim()

        // ISO format YYYY-MM-DD or YYYY/MM/DD
        val isoRegex = Regex("^(\\d{4})[-/.](\\d{1,2})[-/.](\\d{1,2})")
        val isoMatch = isoRegex.find(s)
        if (isoMatch != null) {
            val (y, m, d) = isoMatch.destructured
            return String.format(Locale.ROOT, "%04d-%02d-%02d", y.toInt(), m.toInt(), d.toInt())
        }

        // US or International format: MM/DD/YYYY or DD/MM/YYYY
        val slashRegex = Regex("^(\\d{1,2})[-/.](\\d{1,2})[-/.](\\d{2,4})")
        val slashMatch = slashRegex.find(s)
        if (slashMatch != null) {
            val (p1, p2, yRaw) = slashMatch.destructured
            val year = if (yRaw.length == 2) {
                if (yRaw.toInt() < 70) 2000 + yRaw.toInt() else 1900 + yRaw.toInt()
            } else {
                yRaw.toInt()
            }
            val num1 = p1.toInt()
            val num2 = p2.toInt()

            // If num1 > 12, it must be DD/MM/YYYY
            val month: Int
            val day: Int
            if (num1 > 12) {
                day = num1
                month = num2
            } else {
                month = num1
                day = num2
            }
            return String.format(Locale.ROOT, "%04d-%02d-%02d", year, month, day)
        }

        // Named month e.g. Aug 15, 2026 or 15 Aug 2026
        val monthNames = mapOf(
            "jan" to 1, "feb" to 2, "mar" to 3, "apr" to 4, "may" to 5, "jun" to 6,
            "jul" to 7, "aug" to 8, "sep" to 9, "oct" to 10, "nov" to 11, "dec" to 12
        )
        val textMonth1 = Regex("([a-zA-Z]{3})[a-z]*\\s+(\\d{1,2})(?:\\s*,?\\s*(\\d{2,4}))?", RegexOption.IGNORE_CASE).find(s)
        if (textMonth1 != null) {
            val monthKey = textMonth1.groupValues[1].lowercase(Locale.ROOT)
            val monthNum = monthNames[monthKey] ?: 1
            val dayNum = textMonth1.groupValues[2].toInt()
            val yearNum = textMonth1.groupValues[3].let {
                if (it.isNullOrBlank()) 2026 else if (it.length == 2) 2000 + it.toInt() else it.toInt()
            }
            return String.format(Locale.ROOT, "%04d-%02d-%02d", yearNum, monthNum, dayNum)
        }

        val textMonth2 = Regex("(\\d{1,2})\\s+([a-zA-Z]{3})[a-z]*(?:\\s*,?\\s*(\\d{2,4}))?", RegexOption.IGNORE_CASE).find(s)
        if (textMonth2 != null) {
            val dayNum = textMonth2.groupValues[1].toInt()
            val monthKey = textMonth2.groupValues[2].lowercase(Locale.ROOT)
            val monthNum = monthNames[monthKey] ?: 1
            val yearNum = textMonth2.groupValues[3].let {
                if (it.isNullOrBlank()) 2026 else if (it.length == 2) 2000 + it.toInt() else it.toInt()
            }
            return String.format(Locale.ROOT, "%04d-%02d-%02d", yearNum, monthNum, dayNum)
        }

        return null
    }

    /**
     * Parses CSV table rows and matches headers.
     */
    fun parseCsvStatement(csvText: String): Pair<List<ParsedCsvRow>, String?> {
        val rows = parseCsvContent(csvText)
        if (rows.size < 2) return Pair(emptyList(), "CSV file is empty or missing data.")

        var headerIdx = 0
        var bestScore = -1
        val maxHeaderCheck = minOf(4, rows.size - 1)
        for (i in 0..maxHeaderCheck) {
            val headers = rows[i].map { it.trim().lowercase(Locale.ROOT) }
            var score = 0
            if (findColumn(headers, DATE_ALIASES) != -1) score++
            if (findColumn(headers, DESC_ALIASES) != -1) score++
            if (findColumn(headers, AMOUNT_ALIASES) != -1) score++
            if (findColumn(headers, DEBIT_ALIASES) != -1) score++
            if (findColumn(headers, CREDIT_ALIASES) != -1) score++
            if (score > bestScore) {
                bestScore = score
                headerIdx = i
            }
        }

        val headers = rows[headerIdx].map { it.trim().lowercase(Locale.ROOT) }
        val dateIdx = findColumn(headers, DATE_ALIASES)
        val descIdx = findColumn(headers, DESC_ALIASES)
        val debitIdx = findColumn(headers, DEBIT_ALIASES)
        val creditIdx = findColumn(headers, CREDIT_ALIASES)
        val amountIdx = if (debitIdx == -1 && creditIdx == -1) findColumn(headers, AMOUNT_ALIASES) else -1

        // If headers weren't found by alias, check if row 0 or 1 is just raw columns (e.g. col0: Date, col1: Desc, col2: Amount)
        var actualDateIdx = dateIdx
        var actualDescIdx = descIdx
        var actualAmountIdx = amountIdx
        var actualDebitIdx = debitIdx
        var actualCreditIdx = creditIdx
        var startRow = headerIdx + 1

        if (actualDateIdx == -1 || actualDescIdx == -1 || (actualAmountIdx == -1 && actualDebitIdx == -1 && actualCreditIdx == -1)) {
            // Check if rows look like [Date, Description, Amount] without header
            val candidate = rows.firstOrNull { it.size >= 3 }
            if (candidate != null && parseDateFlexible(candidate[0]) != null && parseAmount(candidate[candidate.size - 1]) != null) {
                actualDateIdx = 0
                actualDescIdx = 1
                actualAmountIdx = candidate.size - 1
                startRow = 0
            } else {
                return Pair(emptyList(), "Could not identify Date, Description, and Amount columns in CSV.")
            }
        }

        val parsed = mutableListOf<ParsedCsvRow>()
        for (i in startRow until rows.size) {
            val r = rows[i]
            if (r.isEmpty() || r.all { it.isBlank() }) continue
            val date = parseDateFlexible(r.getOrNull(actualDateIdx))
            val description = r.getOrNull(actualDescIdx)?.trim() ?: ""
            if (date == null || description.isEmpty()) continue

            var signedAmount: Double? = null
            var mode = "single"
            if (actualAmountIdx != -1) {
                signedAmount = parseAmount(r.getOrNull(actualAmountIdx))
                mode = "single"
            } else {
                val debitVal = parseAmount(r.getOrNull(actualDebitIdx)) ?: 0.0
                val creditVal = parseAmount(r.getOrNull(actualCreditIdx)) ?: 0.0
                signedAmount = creditVal - Math.abs(debitVal)
                mode = "dc"
            }

            if (signedAmount != null && signedAmount != 0.0) {
                parsed.add(ParsedCsvRow(date, description, signedAmount, mode))
            }
        }

        if (parsed.isEmpty()) {
            return Pair(emptyList(), "No valid transaction rows found in CSV.")
        }

        return Pair(parsed, null)
    }

    /**
     * Extracts transactions from unstructured text lines (copy-paste from bank portals).
     */
    fun parseRawTextLines(rawText: String): List<ParsedCsvRow> {
        val result = mutableListOf<ParsedCsvRow>()

        val dateRegex = Regex("(?:\\b\\d{4}[-/.]\\d{1,2}[-/.]\\d{1,2}\\b|\\b\\d{1,2}[-/.]\\d{1,2}[-/.]\\d{2,4}\\b|\\b(?:Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)[a-z]*\\s+\\d{1,2}(?:\\s*,?\\s*\\d{2,4})?|\\b\\d{1,2}\\s+(?:Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)[a-z]*(?:\\s*,?\\s*\\d{2,4})?)", RegexOption.IGNORE_CASE)
        val amountRegex = Regex("([-+]?\\$?\\s*\\(?\\d{1,3}(?:[,.]\\d{3})*(?:[,.]\\d{2})\\)?(?:\\s*(?:DR|CR))?)", RegexOption.IGNORE_CASE)

        val lines = rawText.split(Regex("[\\r\\n]+"))
        for (line in lines) {
            val dateMatch = dateRegex.find(line) ?: continue
            val amountMatches = amountRegex.findAll(line).toList()
            if (amountMatches.isEmpty()) continue

            val dateStr = parseDateFlexible(dateMatch.value) ?: continue

            val amountMatch = amountMatches.last()
            val rawAmt = amountMatch.value
            val num = parseAmount(rawAmt) ?: continue

            var desc = line.replace(dateMatch.value, "").replace(rawAmt, "").trim()
            desc = desc.replace(Regex("[^a-zA-Z0-9\\s\\.-]"), " ").replace(Regex("\\s+"), " ").trim()
            if (desc.length < 2) desc = "Bank Transaction"

            result.add(ParsedCsvRow(dateStr, desc, num, "single"))
        }

        return result
    }

    fun guessCategory(desc: String, isIncome: Boolean): String {
        val d = desc.lowercase(Locale.ROOT)
        val table = if (isIncome) INCOME_KEYWORDS else EXPENSE_KEYWORDS
        for ((cat, words) in table) {
            if (words.any { d.contains(it) }) return cat
        }
        return if (isIncome) "other_inc" else "other_exp"
    }

    fun generateImportKey(date: String, amount: Double, description: String): String {
        val cleanDesc = description.lowercase(Locale.ROOT).replace(Regex("\\s+"), " ").trim()
        return String.format(Locale.ROOT, "%s|%.2f|%s", date, amount, cleanDesc)
    }

    /**
     * Converts raw parsed rows into ImportItem models ready for the import preview UI.
     * Handles sign-flipping for credit cards vs checking accounts, duplicate checks,
     * and intelligent category tagging.
     */
    fun buildImportRows(
        rawList: List<ParsedCsvRow>,
        signFlip: Boolean,
        existingImportKeys: Set<String>
    ): List<ImportItem> {
        return rawList.map { r ->
            val type: String
            val amount: Double
            if (r.mode == "dc") {
                type = if (r.signedAmount < 0) "expense" else "income"
                amount = Math.abs(r.signedAmount)
            } else {
                val isExpense = if (signFlip) r.signedAmount > 0 else r.signedAmount < 0
                type = if (isExpense) "expense" else "income"
                amount = Math.abs(r.signedAmount)
            }
            val cat = guessCategory(r.description, type == "income")
            val key = generateImportKey(r.date, r.signedAmount, r.description)
            val isDup = existingImportKeys.contains(key)
            ImportItem(
                date = r.date,
                description = r.description,
                type = type,
                amount = amount,
                category = cat,
                importKey = key,
                isDuplicate = isDup,
                include = !isDup
            )
        }.sortedByDescending { it.date }
    }
}
