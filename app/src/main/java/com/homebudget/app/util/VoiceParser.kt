package com.homebudget.app.util

import com.homebudget.app.model.CategoryData

data class ParsedVoiceTransaction(
    val amount: Double?,
    val type: String, // "expense" or "income"
    val category: String,
    val note: String,
    val rawText: String
)

object VoiceParser {

    fun parse(rawInput: String): ParsedVoiceTransaction {
        val text = rawInput.lowercase().trim()

        // 1. Detect Type
        val incomeKeywords = listOf(
            "income", "earned", "salary", "paycheck", "deposit", "received", "got paid",
            "freelance", "gift", "refund", "reimbursement", "dividend", "investment"
        )
        val isIncome = incomeKeywords.any { text.contains(it) }
        val type = if (isIncome) "income" else "expense"

        // 2. Extract Amount
        var amount: Double? = null
        // Match pattern like $25.50, 25.50$, 25.50 dollars, 25 bucks, 25
        val numberRegex = Regex("""(?:\$|€|£|₹)?\s*(\d+(?:[\.,]\d{1,2})?)\s*(?:\$|€|£|₹|dollars?|bucks?|euros?|pounds?)?""")
        val match = numberRegex.find(text)
        if (match != null && match.groupValues.size > 1) {
            val numStr = match.groupValues[1].replace(",", ".")
            amount = numStr.toDoubleOrNull()
        }

        // Fallback for simple digits if match didn't find it
        if (amount == null) {
            val simpleDigitRegex = Regex("""\b(\d+(?:[\.,]\d{1,2})?)\b""")
            val digitMatch = simpleDigitRegex.find(text)
            if (digitMatch != null) {
                amount = digitMatch.groupValues[1].replace(",", ".").toDoubleOrNull()
            }
        }

        // 3. Category matching
        var detectedCategory: String? = null

        if (type == "expense") {
            detectedCategory = when {
                containsAny(text, "grocery", "groceries", "supermarket", "walmart", "trader joe", "market", "food store") -> "groceries"
                containsAny(text, "rent", "housing", "mortgage", "lease", "apartment") -> "housing"
                containsAny(text, "utility", "utilities", "electricity", "water bill", "gas bill", "wifi", "internet", "power bill") -> "utilities"
                containsAny(text, "transport", "uber", "lyft", "taxi", "gasoline", "gas", "fuel", "car", "parking", "bus", "subway", "metro") -> "transport"
                containsAny(text, "dining", "restaurant", "lunch", "dinner", "breakfast", "coffee", "cafe", "starbucks", "food", "burger", "pizza", "eat") -> "dining"
                containsAny(text, "health", "doctor", "pharmacy", "medicine", "hospital", "gym", "dental", "clinic") -> "health"
                containsAny(text, "shopping", "clothes", "amazon", "shoes", "electronics", "mall") -> "shopping"
                containsAny(text, "fun", "movie", "cinema", "entertainment", "game", "concert", "ticket") -> "entertainment"
                containsAny(text, "subscription", "netflix", "spotify", "hulu", "app store", "membership") -> "subscriptions"
                containsAny(text, "debt", "credit card", "loan") -> "debt"
                containsAny(text, "family", "kids", "school", "baby", "childcare") -> "family"
                else -> "other_exp"
            }
        } else {
            detectedCategory = when {
                containsAny(text, "salary", "paycheck", "payday", "wages", "job") -> "salary"
                containsAny(text, "freelance", "side hustle", "client", "gig") -> "freelance"
                containsAny(text, "gift", "present", "birthday") -> "gift"
                containsAny(text, "refund", "reimbursement", "cashback") -> "refund"
                containsAny(text, "investment", "dividend", "stocks", "crypto") -> "investment"
                else -> "other_inc"
            }
        }

        val finalCategory = detectedCategory ?: (if (type == "income") CategoryData.INCOME_CATEGORIES.first().id else CategoryData.EXPENSE_CATEGORIES.first().id)

        // 4. Generate clean note from spoken text
        var cleanNote = rawInput.trim()
        // Remove amount string if present
        if (amount != null) {
            val amountStr = match?.value ?: ""
            if (amountStr.isNotBlank()) {
                cleanNote = cleanNote.replace(amountStr, "", ignoreCase = true)
            }
        }
        // Remove common filler words: "spent", "on", "for", "dollars", "bucks", "added", "spent on", "income of"
        cleanNote = cleanNote.replace(Regex("""(?i)\b(spent|earned|received|paid|for|on|dollars?|bucks?|euros?|pounds?|income of|expense of|add|added|a|an)\b"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()

        if (cleanNote.isBlank()) {
            cleanNote = CategoryData.getCategory(finalCategory).name
        }

        return ParsedVoiceTransaction(
            amount = amount,
            type = type,
            category = finalCategory,
            note = cleanNote.replaceFirstChar { it.uppercase() },
            rawText = rawInput
        )
    }

    private fun containsAny(text: String, vararg keywords: String): Boolean {
        return keywords.any { text.contains(it) }
    }
}
