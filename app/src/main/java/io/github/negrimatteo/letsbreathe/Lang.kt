package io.github.negrimatteo.letsbreathe

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

// Lingua dell'app, scelta nella scheda Info o nel consenso iniziale.
// Ogni testo è scritto nelle due lingue nel punto in cui compare: L("Inspira", "Inhale").
// Lang.current è uno stato Compose: cambiandolo, l'interfaccia si ridisegna subito.

enum class AppLanguage(val code: String, val displayName: String, val locale: Locale) {
    ITALIAN("it", "Italiano", Locale.ITALY),
    ENGLISH("en", "English", Locale.US);

    companion object {
        /** Finché l'utente non sceglie, l'app segue il telefono: italiano se è in italiano, altrimenti inglese. */
        val systemDefault: AppLanguage
            get() = if (Locale.getDefault().language == "it") ITALIAN else ENGLISH

        fun from(code: String?): AppLanguage = entries.firstOrNull { it.code == code } ?: systemDefault
    }
}

object Lang {
    var current by mutableStateOf(AppLanguage.systemDefault)

    fun set(language: AppLanguage) {
        current = language
        Prefs.sp.edit().putString(Prefs.LANGUAGE, language.code).apply()
    }
}

/** Testo nella lingua scelta. */
fun L(italian: String, english: String): String =
    if (Lang.current == AppLanguage.ITALIAN) italian else english

/** Impostazioni semplici, salvate dal sistema sul dispositivo. */
object Prefs {
    const val LANGUAGE = "appLanguage"
    const val CONSENT = "acceptedConsentVersion"
    const val PROFILES = "profiles"
    const val SELECTED_PROFILE = "selectedProfileID"
    const val APNEA_SOUND = "apneaSound"
    const val APNEA_HAPTICS = "apneaHaptics"
    const val TAG_COLORS = "tagColors"
    const val HISTORY_KIND = "historyKind"

    lateinit var sp: SharedPreferences

    fun init(context: Context) {
        sp = context.getSharedPreferences("letsbreathe", Context.MODE_PRIVATE)
        Lang.current = AppLanguage.from(sp.getString(LANGUAGE, null))
    }
}

// MARK: - Date e numeri

private fun localDate(millis: Long) = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault())

// I formattatori costano: se ne crea uno per lingua e lo si riusa.
private class Formatters(locale: Locale) {
    val dateTime: DateTimeFormatter = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT).withLocale(locale)
    val time: DateTimeFormatter = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale)
    val dayMonth: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM", locale)
}

private val formatters = AppLanguage.entries.associateWith { Formatters(it.locale) }
private val currentFormatters get() = formatters.getValue(Lang.current)

/** "5 dic 2025, 18:30" nella lingua dell'app, non in quella del telefono. */
fun formatDateTime(millis: Long): String = currentFormatters.dateTime.format(localDate(millis))

fun formatTime(millis: Long): String = currentFormatters.time.format(localDate(millis))

/** "5 dic" per gli assi dei grafici. */
fun formatDayMonth(millis: Long): String = currentFormatters.dayMonth.format(localDate(millis))

/** 75 -> "1:15" */
fun Int.clockString(): String = String.format(Locale.US, "%d:%02d", this / 60, this % 60)

/** 83.47 -> "1:23.4" */
fun Double.stopwatchString(): String {
    val tenths = (maxOf(this, 0.0) * 10).toInt()
    return String.format(Locale.US, "%d:%02d.%d", tenths / 600, (tenths / 10) % 60, tenths % 10)
}

fun Double?.whole(): String = this?.let { Math.round(it).toString() } ?: "-"
