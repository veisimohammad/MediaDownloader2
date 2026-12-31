package com.example.core.common

import com.example.domain.model.AppLanguage
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

object Formatters {
    private val persianDigits = charArrayOf('۰', '۱', '۲', '۳', '۴', '۵', '۶', '۷', '۸', '۹')

    fun localizeDigits(input: String, language: AppLanguage): String {
        if (language != AppLanguage.PERSIAN) return input
        val sb = StringBuilder(input.length)
        for (ch in input) {
            if (ch in '0'..'9') {
                sb.append(persianDigits[ch - '0'])
            } else {
                sb.append(ch)
            }
        }
        return sb.toString()
    }

    fun formatBytes(bytes: Long, language: AppLanguage): String {
        if (bytes < 0L) {
            return if (language == AppLanguage.PERSIAN) "نامشخص" else "Unknown"
        }
        val unitsEn = arrayOf("B", "KB", "MB", "GB", "TB")
        val unitsFa = arrayOf("بایت", "کیلوبایت", "مگابایت", "گیگابایت", "ترابایت")
        val units = if (language == AppLanguage.PERSIAN) unitsFa else unitsEn
        var value = bytes.toDouble()
        var index = 0
        while (value >= 1024.0 && index < units.lastIndex) {
            value /= 1024.0
            index++
        }
        val formatted = if (index == 0) {
            String.format(Locale.US, "%.0f", value)
        } else {
            String.format(Locale.US, "%.1f", value)
        }
        return "${localizeDigits(formatted, language)} ${units[index]}"
    }

    fun formatSpeed(bytesPerSec: Long, language: AppLanguage): String {
        if (bytesPerSec <= 0L) return if (language == AppLanguage.PERSIAN) "۰ بایت/ث" else "0 B/s"
        val suffix = if (language == AppLanguage.PERSIAN) "/ث" else "/s"
        return "${formatBytes(bytesPerSec, language)}$suffix"
    }

    fun formatDuration(seconds: Long?, language: AppLanguage): String {
        if (seconds == null || seconds < 0L) return ""
        val h = seconds / 3600
        val m = (seconds % 3600) / 60
        val s = seconds % 60
        val raw = if (h > 0) {
            String.format(Locale.US, "%d:%02d:%02d", h, m, s)
        } else {
            String.format(Locale.US, "%02d:%02d", m, s)
        }
        return localizeDigits(raw, language)
    }

    fun formatEta(seconds: Long?, language: AppLanguage): String {
        if (seconds == null || seconds <= 0L || seconds > 86_400L * 7) {
            return if (language == AppLanguage.PERSIAN) "در حال محاسبه…" else "Calculating…"
        }
        val h = seconds / 3600
        val m = (seconds % 3600) / 60
        val s = seconds % 60
        return if (language == AppLanguage.PERSIAN) {
            when {
                h > 0 -> "${localizeDigits("$h", language)} ساعت ${localizeDigits("$m", language)} دق"
                m > 0 -> "${localizeDigits("$m", language)} دق ${localizeDigits("$s", language)} ث"
                else -> "${localizeDigits("$s", language)} ثانیه"
            }
        } else {
            when {
                h > 0 -> "${h}h ${m}m"
                m > 0 -> "${m}m ${s}s"
                else -> "${s}s"
            }
        }
    }

    fun formatPercent(fraction: Float, language: AppLanguage): String {
        val pct = (fraction.coerceIn(0f, 1f) * 100f).toInt()
        return if (language == AppLanguage.PERSIAN) {
            "${localizeDigits("$pct", language)}٪"
        } else {
            "$pct%"
        }
    }

    fun formatDateTime(timestampMillis: Long, language: AppLanguage): String {
        if (timestampMillis <= 0L) return ""
        val locale = if (language == AppLanguage.PERSIAN) Locale("fa", "IR") else Locale.US
        val pattern = if (language == AppLanguage.PERSIAN) "yyyy/MM/dd  HH:mm" else "MMM dd, yyyy  HH:mm"
        val formatted = SimpleDateFormat(pattern, locale).format(Date(timestampMillis))
        return localizeDigits(formatted, language)
    }

    fun computeEtaSeconds(remainingBytes: Long, speedBytesPerSec: Long): Long? {
        if (remainingBytes <= 0L || speedBytesPerSec <= 0L) return null
        return abs(remainingBytes / speedBytesPerSec)
    }
}
