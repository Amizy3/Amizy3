package com.homebudget.app.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.util.Base64
import com.homebudget.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.ByteArrayOutputStream
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.util.regex.Pattern

object PdfStatementParser {

    /**
     * Reads a PDF file Uri from the content resolver, extracts transactions,
     * and returns a list of ParsedCsvRow items (date, description, signedAmount, mode).
     *
     * Multiple fallback pipeline:
     * 1. Gemini Multimodal direct PDF upload (base64 inlineData) using modern models.
     * 2. PdfRenderer page rendering -> Multimodal image analysis (handles image-only scanned PDFs!).
     * 3. Robust local text stream decompression + extraction from raw PDF bytecode (FlateDecode/uncompressed strings).
     * 4. Text-based Gemini parsing if API key is present.
     * 5. Local Regex statement table parsing (works completely offline!).
     */
    suspend fun parsePdfUri(context: Context, uri: Uri): Pair<List<ParsedCsvRow>, String?> = withContext(Dispatchers.IO) {
        try {
            val inputStream = context.contentResolver.openInputStream(uri)
                ?: return@withContext Pair(emptyList(), "Could not open selected PDF file.")

            val pdfBytes = inputStream.use { it.readBytes() }
            if (pdfBytes.isEmpty()) {
                return@withContext Pair(emptyList(), "The selected PDF file is empty.")
            }

            val apiKey = BuildConfig.GEMINI_API_KEY.trim()

            // 1. First Priority: Direct Multimodal Gemini with PDF bytes
            if (apiKey.isNotBlank()) {
                val directParsed = parsePdfDirectWithGemini(pdfBytes, apiKey)
                if (directParsed != null && directParsed.isNotEmpty()) {
                    return@withContext Pair(directParsed, null)
                }
            }

            // 2. Extract Text locally from PDF bytes (handles both plain and FlateDecode compressed streams)
            val extractedText = extractTextFromPdfBytes(pdfBytes)

            // If we have extracted text and Gemini API key, run AI text extraction
            if (extractedText.isNotBlank() && apiKey.isNotBlank()) {
                val textParsed = parsePdfTextWithGeminiPrompt(extractedText, apiKey)
                if (textParsed != null && textParsed.isNotEmpty()) {
                    return@withContext Pair(textParsed, null)
                }
            }

            // 3. Local Deterministic Parser on extracted text (no internet/API needed)
            if (extractedText.isNotBlank()) {
                val localParsed = StatementImportParser.parseRawTextLines(extractedText)
                if (localParsed.isNotEmpty()) {
                    return@withContext Pair(localParsed, null)
                }
            }

            // 4. Scanned PDF fallback: render first 3 pages as images with Android PdfRenderer and send to Gemini
            if (apiKey.isNotBlank()) {
                val imageParsed = parseScannedPdfWithRenderer(context, uri, apiKey)
                if (imageParsed != null && imageParsed.isNotEmpty()) {
                    return@withContext Pair(imageParsed, null)
                }
            }

            // 5. Final fallback: try raw statement parser on whatever lines we got
            val fallbackParsed = StatementImportParser.parseRawTextLines(String(pdfBytes, Charsets.ISO_8859_1))
            if (fallbackParsed.isNotEmpty()) {
                return@withContext Pair(fallbackParsed, null)
            }

            Pair(emptyList(), "Could not extract transactions from this PDF. Please check that the PDF contains valid bank/card transaction tables or try copy-pasting the text into the Paste tab.")
        } catch (e: Exception) {
            Pair(emptyList(), "Error reading PDF file: ${e.localizedMessage ?: e.message}")
        }
    }

    /**
     * Sends raw PDF bytes directly to Gemini Multimodal API as base64 inlineData.
     * Uses approved modern models: gemini-3.5-flash or gemini-flash-latest.
     */
    private fun parsePdfDirectWithGemini(pdfBytes: ByteArray, apiKey: String): List<ParsedCsvRow>? {
        return try {
            val base64Pdf = Base64.encodeToString(pdfBytes, Base64.NO_WRAP)
            val modelsToTry = listOf("gemini-3.5-flash", "gemini-flash-latest", "gemini-2.5-flash")

            for (model in modelsToTry) {
                val result = callGeminiMultimodalPdf(base64Pdf, apiKey, model)
                if (result != null && result.isNotEmpty()) {
                    return result
                }
            }
            null
        } catch (e: Exception) {
            null
        }
    }

    private fun callGeminiMultimodalPdf(base64Pdf: String, apiKey: String, modelName: String): List<ParsedCsvRow>? {
        return try {
            val urlString = "https://generativelanguage.googleapis.com/v1beta/models/$modelName:generateContent?key=$apiKey"
            val url = URL(urlString)
            val connection = url.openConnection() as HttpURLConnection
            connection.requestMethod = "POST"
            connection.setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            connection.doOutput = true
            connection.connectTimeout = 30000
            connection.readTimeout = 30000

            val promptText = """
                Extract all bank and credit card statement transactions from this document.
                Return ONLY a valid JSON array of objects with these exact keys:
                - "date": string formatted as YYYY-MM-DD
                - "description": merchant, vendor, or transaction description
                - "amount": float numeric value. MUST be negative for expenses/debits/withdrawals/purchases (e.g. -45.50), and positive for deposits/payments/credits/income (e.g. 1500.00).
                
                Exclude account summary lines, previous balances, fees totals, or opening/closing balances. Return only individual transactions.
                Do NOT wrap in markdown explanation. Return pure JSON array.
            """.trimIndent()

            val partsArray = JSONArray().apply {
                put(JSONObject().apply {
                    put("inlineData", JSONObject().apply {
                        put("mimeType", "application/pdf")
                        put("data", base64Pdf)
                    })
                })
                put(JSONObject().apply {
                    put("text", promptText)
                })
            }

            val requestJson = JSONObject().apply {
                put("contents", JSONArray().put(JSONObject().apply {
                    put("role", "user")
                    put("parts", partsArray)
                }))
                put("generationConfig", JSONObject().apply {
                    put("responseMimeType", "application/json")
                    put("temperature", 0.1)
                })
            }

            OutputStreamWriter(connection.outputStream, "UTF-8").use { writer ->
                writer.write(requestJson.toString())
                writer.flush()
            }

            if (connection.responseCode == 200) {
                BufferedReader(InputStreamReader(connection.inputStream, "UTF-8")).use { reader ->
                    val respStr = reader.readText()
                    val jsonResp = JSONObject(respStr)
                    val candidates = jsonResp.optJSONArray("candidates")
                    if (candidates != null && candidates.length() > 0) {
                        val textResult = candidates.getJSONObject(0)
                            .optJSONObject("content")
                            ?.optJSONArray("parts")
                            ?.getJSONObject(0)
                            ?.optString("text")

                        if (!textResult.isNullOrBlank()) {
                            return parseJsonTransactionArray(textResult)
                        }
                    }
                }
            }
            null
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Fallback for image-based/scanned PDFs using Android native PdfRenderer.
     * Renders up to 3 pages to JPEG base64 and asks Gemini to extract transaction tables.
     */
    private fun parseScannedPdfWithRenderer(context: Context, uri: Uri, apiKey: String): List<ParsedCsvRow>? {
        var pfd: ParcelFileDescriptor? = null
        var renderer: PdfRenderer? = null
        return try {
            pfd = context.contentResolver.openFileDescriptor(uri, "r") ?: return null
            renderer = PdfRenderer(pfd)
            val pageCount = minOf(renderer.pageCount, 3)
            val partsArray = JSONArray()

            for (pageIndex in 0 until pageCount) {
                val page = renderer.openPage(pageIndex)
                val width = minOf(page.width, 1400)
                val height = (page.height * (width.toFloat() / page.width)).toInt()
                val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                page.close()

                val stream = ByteArrayOutputStream()
                bitmap.compress(Bitmap.CompressFormat.JPEG, 85, stream)
                val base64Img = Base64.encodeToString(stream.toByteArray(), Base64.NO_WRAP)
                bitmap.recycle()

                partsArray.put(JSONObject().apply {
                    put("inlineData", JSONObject().apply {
                        put("mimeType", "image/jpeg")
                        put("data", base64Img)
                    })
                })
            }

            partsArray.put(JSONObject().apply {
                put("text", """
                    Extract all bank and credit card statement transactions from these document page images.
                    Return ONLY a JSON array of objects with keys:
                    - "date": string in YYYY-MM-DD
                    - "description": merchant or transaction details
                    - "amount": float number (negative for debits/purchases/expenses, positive for deposits/credits).
                    Return only the JSON array.
                """.trimIndent())
            })

            val urlString = "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash:generateContent?key=$apiKey"
            val url = URL(urlString)
            val connection = url.openConnection() as HttpURLConnection
            connection.requestMethod = "POST"
            connection.setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            connection.doOutput = true
            connection.connectTimeout = 30000
            connection.readTimeout = 30000

            val requestJson = JSONObject().apply {
                put("contents", JSONArray().put(JSONObject().apply {
                    put("role", "user")
                    put("parts", partsArray)
                }))
                put("generationConfig", JSONObject().apply {
                    put("responseMimeType", "application/json")
                    put("temperature", 0.1)
                })
            }

            OutputStreamWriter(connection.outputStream, "UTF-8").use { writer ->
                writer.write(requestJson.toString())
                writer.flush()
            }

            if (connection.responseCode == 200) {
                BufferedReader(InputStreamReader(connection.inputStream, "UTF-8")).use { reader ->
                    val resp = reader.readText()
                    val candidates = JSONObject(resp).optJSONArray("candidates")
                    val text = candidates?.getJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts")?.getJSONObject(0)?.optString("text")
                    if (!text.isNullOrBlank()) {
                        return parseJsonTransactionArray(text)
                    }
                }
            }
            null
        } catch (e: Exception) {
            null
        } finally {
            try { renderer?.close() } catch (ignored: Exception) {}
            try { pfd?.close() } catch (ignored: Exception) {}
        }
    }

    private fun parsePdfTextWithGeminiPrompt(rawText: String, apiKey: String): List<ParsedCsvRow>? {
        return try {
            val urlString = "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash:generateContent?key=$apiKey"
            val url = URL(urlString)
            val connection = url.openConnection() as HttpURLConnection
            connection.requestMethod = "POST"
            connection.setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            connection.doOutput = true
            connection.connectTimeout = 25000
            connection.readTimeout = 25000

            val prompt = """
                Extract all transactions from this bank statement text.
                Return ONLY a JSON array of objects with keys:
                - "date": string in YYYY-MM-DD format
                - "description": merchant, vendor, or transaction note
                - "amount": numeric float (negative for debit/expense, positive for credit/deposit).
                
                Statement text:
                ${rawText.take(20000)}
            """.trimIndent()

            val requestJson = JSONObject().apply {
                put("contents", JSONArray().put(JSONObject().apply {
                    put("role", "user")
                    put("parts", JSONArray().put(JSONObject().put("text", prompt)))
                }))
                put("generationConfig", JSONObject().apply {
                    put("responseMimeType", "application/json")
                })
            }

            OutputStreamWriter(connection.outputStream, "UTF-8").use { writer ->
                writer.write(requestJson.toString())
                writer.flush()
            }

            if (connection.responseCode == 200) {
                BufferedReader(InputStreamReader(connection.inputStream, "UTF-8")).use { reader ->
                    val resp = reader.readText()
                    val candidates = JSONObject(resp).optJSONArray("candidates")
                    val text = candidates?.getJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts")?.getJSONObject(0)?.optString("text")
                    if (!text.isNullOrBlank()) {
                        return parseJsonTransactionArray(text)
                    }
                }
            }
            null
        } catch (e: Exception) {
            null
        }
    }

    private fun parseJsonTransactionArray(jsonStr: String): List<ParsedCsvRow> {
        return StatementImportParser.parseJsonStatement(jsonStr).first
    }

    /**
     * Extracts text strings from PDF raw byte arrays.
     * Decompresses FlateDecode (zlib) streams and reads both literal (text) strings and hex strings.
     */
    fun extractTextFromPdfBytes(bytes: ByteArray): String {
        val sb = StringBuilder()
        try {
            // 1. Direct text extraction from uncompressed stream portions
            val rawContent = String(bytes, Charsets.ISO_8859_1)
            extractPdfTextTokens(rawContent, sb)

            // 2. Decompress Deflate/FlateDecode stream blocks
            val streamPattern = Pattern.compile("stream[\\r\\n]+([\\s\\S]*?)[\\r\\n]+endstream")
            val streamMatcher = streamPattern.matcher(rawContent)

            while (streamMatcher.find()) {
                val start = streamMatcher.start(1)
                val end = streamMatcher.end(1)
                if (end > start) {
                    val streamBytes = bytes.copyOfRange(start, end)
                    val decompressed = decompressZlib(streamBytes)
                    if (decompressed != null) {
                        val decompText = String(decompressed, Charsets.ISO_8859_1)
                        extractPdfTextTokens(decompText, sb)
                    }
                }
            }

            // 3. Fallback: line-by-line sanitization of printable characters
            if (sb.length < 50) {
                val lines = rawContent.split(Regex("[\\r\\n]+"))
                for (line in lines) {
                    val cleanLine = line.replace(Regex("[^a-zA-Z0-9\\s\\.,\\$/\\-:\\(\\)%]"), " ").trim()
                    if (cleanLine.length > 5 && cleanLine.contains(Regex("\\d"))) {
                        sb.append(cleanLine).append("\n")
                    }
                }
            }
        } catch (e: Exception) {
            // ignore
        }
        return sb.toString()
    }

    private fun extractPdfTextTokens(content: String, sb: StringBuilder) {
        try {
            // Pattern for standard PDF strings in parenthesis: (text) Tj or [(text)] TJ
            val pdfTextPattern = Pattern.compile("\\(([^()\\\\]*(?:\\\\.[^()\\\\]*)*)\\)\\s*(?:Tj|'|\")|\\[([^\\]]+)\\]\\s*TJ")
            val matcher = pdfTextPattern.matcher(content)

            while (matcher.find()) {
                val singleStr = matcher.group(1)
                val arrayStr = matcher.group(2)

                if (singleStr != null) {
                    val unescaped = unescapePdfString(singleStr)
                    sb.append(unescaped).append(" ")
                } else if (arrayStr != null) {
                    val arrayMatcher = Pattern.compile("\\(([^()\\\\]*(?:\\\\.[^()\\\\]*)*)\\)").matcher(arrayStr)
                    while (arrayMatcher.find()) {
                        val arrElem = arrayMatcher.group(1) ?: ""
                        sb.append(unescapePdfString(arrElem))
                    }
                    sb.append(" ")
                }
            }

            // Hex strings <323032362D30382D3031>
            val hexPattern = Pattern.compile("<([0-9a-fA-F]{4,})>")
            val hexMatcher = hexPattern.matcher(content)
            while (hexMatcher.find()) {
                val hexStr = hexMatcher.group(1) ?: ""
                val decoded = decodeHexPdfString(hexStr)
                if (decoded.length > 2) {
                    sb.append(decoded).append(" ")
                }
            }
            sb.append("\n")
        } catch (e: Exception) {
            // ignore
        }
    }

    private fun decompressZlib(data: ByteArray): ByteArray? {
        return try {
            val inflater = java.util.zip.Inflater(false)
            inflater.setInput(data)
            val outputStream = ByteArrayOutputStream(data.size * 2)
            val buffer = ByteArray(2048)
            while (!inflater.finished()) {
                val count = inflater.inflate(buffer)
                if (count == 0) {
                    if (inflater.needsInput() || inflater.needsDictionary()) break
                }
                outputStream.write(buffer, 0, count)
            }
            inflater.end()
            val result = outputStream.toByteArray()
            if (result.isNotEmpty()) result else null
        } catch (e: Exception) {
            // Try with nowrap=true
            try {
                val inflater = java.util.zip.Inflater(true)
                inflater.setInput(data)
                val outputStream = ByteArrayOutputStream(data.size * 2)
                val buffer = ByteArray(2048)
                while (!inflater.finished()) {
                    val count = inflater.inflate(buffer)
                    if (count == 0) break
                    outputStream.write(buffer, 0, count)
                }
                inflater.end()
                val result = outputStream.toByteArray()
                if (result.isNotEmpty()) result else null
            } catch (e2: Exception) {
                null
            }
        }
    }

    private fun decodeHexPdfString(hex: String): String {
        return try {
            val sb = StringBuilder()
            var i = 0
            while (i < hex.length - 1) {
                val hexByte = hex.substring(i, i + 2)
                val code = hexByte.toInt(16)
                if (code in 32..126) {
                    sb.append(code.toChar())
                }
                i += 2
            }
            sb.toString()
        } catch (e: Exception) {
            ""
        }
    }

    private fun unescapePdfString(s: String): String {
        return s.replace("\\n", "\n")
            .replace("\\r", "\r")
            .replace("\\t", "\t")
            .replace("\\(", "(")
            .replace("\\)", ")")
            .replace("\\\\", "\\")
    }

    fun parsePdfTextLocally(rawText: String): List<ParsedCsvRow> {
        return StatementImportParser.parseRawTextLines(rawText)
    }
}
