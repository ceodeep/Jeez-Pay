package com.jeezpay.app.tx

import com.jeezpay.app.network.dto.TransactionDto
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Single source of truth for how a wallet transaction is labelled, signed and
 * dated across the app (list rows, day headers, details sheet).
 */
object TransactionPresentation {

    private val FRACTION_RE = Regex("(\\.\\d{3})\\d+")

    private val INPUT_PATTERNS = listOf(
        "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
        "yyyy-MM-dd'T'HH:mm:ssXXX",
        "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
        "yyyy-MM-dd'T'HH:mm:ss'Z'",
        "yyyy-MM-dd'T'HH:mm:ss.SSSZ",
        "yyyy-MM-dd'T'HH:mm:ssZ",
        "yyyy-MM-dd HH:mm:ss.SSS",
        "yyyy-MM-dd HH:mm:ss"
    )

    private val CREDIT_TYPES = setOf("credit", "cash_in", "swap_in", "deposit", "refund", "receive")
    private val DEBIT_TYPES = setOf("debit", "cash_out", "swap_out", "withdraw", "withdrawal", "send", "transfer")

    fun type(tx: TransactionDto): String = (tx.type ?: "").trim().lowercase(Locale.US)

    fun description(tx: TransactionDto): String = tx.description?.trim().orEmpty()

    fun isSwap(tx: TransactionDto): Boolean {
        val t = type(tx)
        return t == "swap_in" || t == "swap_out"
    }

    fun isCredit(tx: TransactionDto): Boolean {
        val t = type(tx)
        return t in CREDIT_TYPES || t.contains("receive") || t.contains("deposit") || t.contains("refund")
    }

    fun isDebit(tx: TransactionDto): Boolean {
        val t = type(tx)
        return t in DEBIT_TYPES || t.contains("send") || t.contains("withdraw")
    }

    fun title(tx: TransactionDto): String {
        val t = type(tx)
        val d = description(tx)
        return when {
            d.equals("Transfer fee", ignoreCase = true) -> "Transfer Fee"
            t == "swap_in" -> "Swap Received"
            t == "swap_out" -> "Swap Sent"
            t == "credit" && d.contains("admin", ignoreCase = true) -> "Wallet Top-up"
            t == "credit" -> "Received Money"
            t == "debit" -> "Sent Money"
            t == "cash_in" -> "Cash Deposit"
            t == "cash_out" -> "Cash Withdrawal"
            t.contains("withdraw") -> "Withdrawal"
            t.contains("deposit") -> "Deposit"
            t.contains("receive") -> "Received Money"
            t.contains("send") -> "Sent Money"
            t.isNotBlank() -> prettify(t)
            else -> "Transaction"
        }
    }

    fun subtitle(tx: TransactionDto): String {
        val t = type(tx)
        val d = description(tx)
        return when {
            d.equals("Transfer fee", ignoreCase = true) -> "Transfer fee"
            t == "swap_in" -> d.ifBlank { "Currency swap received" }
            t == "swap_out" -> d.ifBlank { "Currency swap sent" }
            t == "credit" -> d.ifBlank { "Money received" }
            t == "debit" -> d.ifBlank { "Money sent" }
            t == "cash_in" -> d.ifBlank { "Cash deposit" }
            t == "cash_out" -> d.ifBlank { "Cash withdrawal" }
            else -> d.ifBlank { "—" }
        }
    }

    fun status(tx: TransactionDto): String = "Completed"

    private fun prettify(raw: String): String =
        raw.replace("_", " ")
            .replace("-", " ")
            .split(" ")
            .filter { it.isNotBlank() }
            .joinToString(" ") { w -> w.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.US) else it.toString() } }
            .ifBlank { "Transaction" }

    // ---------------------------------------------------------------------
    // Dates: the API returns Postgres timestamps such as
    // 2026-12-30T17:34:52.690911+00:00 — microseconds + numeric offset.
    // SimpleDateFormat only understands milliseconds, so normalise first.
    // ---------------------------------------------------------------------

    fun parseDate(raw: String?): Date? {
        if (raw.isNullOrBlank()) return null
        val cleaned = FRACTION_RE.replace(raw.trim()) { it.groupValues[1] }

        for (pattern in INPUT_PATTERNS) {
            try {
                val fmt = SimpleDateFormat(pattern, Locale.US)
                fmt.isLenient = false
                if (pattern.contains("'Z'")) {
                    fmt.timeZone = TimeZone.getTimeZone("UTC")
                }
                val parsed = fmt.parse(cleaned)
                if (parsed != null) return parsed
            } catch (_: Exception) {
                // try next pattern
            }
        }
        return null
    }

    fun dayKey(date: Date?): String? {
        if (date == null) return null
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(date)
    }

    fun dayKey(raw: String?): String? = dayKey(parseDate(raw))

    /** "Today", "Yesterday", "Tue, Dec 29" or "Dec 29, 2025". */
    fun dayLabel(date: Date?, now: Calendar = Calendar.getInstance()): String {
        if (date == null) return "Earlier"
        val today = dayKey(now.time)
        val yesterday = Calendar.getInstance().apply {
            time = now.time
            add(Calendar.DAY_OF_YEAR, -1)
        }.let { dayKey(it.time) }
        val key = dayKey(date)

        return when (key) {
            today -> "Today"
            yesterday -> "Yesterday"
            else -> {
                val sameYear = Calendar.getInstance().apply { time = date }.get(Calendar.YEAR) == now.get(Calendar.YEAR)
                val pattern = if (sameYear) "EEE, MMM d" else "MMM d, yyyy"
                SimpleDateFormat(pattern, Locale.US).format(date)
            }
        }
    }

    /** "Dec 30, 2026 • 7:34 PM" in the device timezone. */
    fun dateTime(raw: String?): String {
        val date = parseDate(raw) ?: return raw?.take(10) ?: "—"
        return SimpleDateFormat("MMM d, yyyy • h:mm a", Locale.US).format(date)
    }
}
