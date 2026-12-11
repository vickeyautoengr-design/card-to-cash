package com.cardtocash.core.util

import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToLong

object Formatters {
    private val inrLocale = Locale("en", "IN")

    fun formatInr(paise: Long): String {
        val rupees = paise / 100.0
        val fmt = NumberFormat.getCurrencyInstance(inrLocale)
        fmt.maximumFractionDigits = 2
        fmt.minimumFractionDigits = 2
        return fmt.format(rupees)
    }

    fun formatPercent(ratePercent: Double): String {
        val clean = if (ratePercent % 1.0 == 0.0) {
            ratePercent.toInt().toString()
        } else {
            ratePercent.toBigDecimal().stripTrailingZeros().toPlainString()
        }
        return "$clean%"
    }

    fun formatDateTime(millis: Long?): String {
        if (millis == null || millis <= 0L) return "-"
        val sdf = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.ENGLISH)
        return sdf.format(Date(millis))
    }

    fun formatDateOnly(millis: Long?): String {
        if (millis == null || millis <= 0L) return "-"
        val sdf = SimpleDateFormat("dd MMM yyyy", Locale.ENGLISH)
        return sdf.format(Date(millis))
    }

    /**
     * Normalizes user-entered mobile number into E.164 (+91XXXXXXXXXX for 10-digit Indian numbers).
     */
    fun normalizeMobileInput(raw: String): String? {
        val cleaned = raw.trim().replace(Regex("[\\s\\-()]"), "")
        return when {
            cleaned.matches(Regex("^[6-9]\\d{9}$")) -> "+91$cleaned"
            cleaned.matches(Regex("^91[6-9]\\d{9}$")) -> "+$cleaned"
            cleaned.matches(Regex("^\\+[1-9]\\d{7,14}$")) -> cleaned
            else -> null
        }
    }

    fun rupeesInputToPaise(raw: String): Long? {
        val amount = raw.trim().replace(",", "").toDoubleOrNull() ?: return null
        if (!amount.isFinite() || amount <= 0.0) return null
        val paise = (amount * 100.0).roundToLong()
        return if (paise > 0L) paise else null
    }

    fun containsSensitiveCardDigits(raw: String): Boolean {
        val compact = raw.replace(Regex("[\\s-]"), "")
        if (Regex("\\d{13,19}").containsMatchIn(compact)) return true
        if (Regex("\\b(cvv|cvc|pin)\\s*[:=]?\\s*\\d{3,6}\\b", RegexOption.IGNORE_CASE).containsMatchIn(raw)) {
            return true
        }
        return false
    }
}
