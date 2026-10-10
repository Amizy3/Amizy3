package com.homebudget.app.util

// Backward-compatibility delegator to StatementImportParser
object CsvParser {
    fun parseCsvContent(text: String): List<List<String>> = StatementImportParser.parseCsvContent(text)
    fun guessCategory(desc: String, isIncome: Boolean): String = StatementImportParser.guessCategory(desc, isIncome)
    fun generateImportKey(date: String, amount: Double, description: String): String = StatementImportParser.generateImportKey(date, amount, description)
    fun parseBankCsv(csvText: String): Pair<List<ParsedCsvRow>, String?> = StatementImportParser.parseStatementText(csvText)
    fun buildImportRows(
        rawList: List<ParsedCsvRow>,
        signFlip: Boolean,
        existingImportKeys: Set<String>
    ): List<ImportItem> = StatementImportParser.buildImportRows(rawList, signFlip, existingImportKeys)
}
