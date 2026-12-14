package io.github.negrimatteo.letsbreathe

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.io.File
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

// MARK: - Modello dello storico
// Date in millisecondi dal 1970, durate in secondi.

fun newId(): String = UUID.randomUUID().toString()

/** Un tentativo di apnea all'interno di una sessione. */
@Serializable
data class ApneaAttempt(
    val id: String = newId(),
    val start: Long,
    val duration: Double,
    /** Ha superato il tentativo precedente della stessa sessione. */
    val beatPrevious: Boolean,
    /** Recupero prima di questo tentativo, in secondi: null per il primo della sessione. */
    val restBefore: Double? = null,
)

@Serializable
data class ApneaSession(
    val id: String = newId(),
    val start: Long,
    val end: Long,
    val attempts: List<ApneaAttempt>,
    val tags: List<String> = emptyList(),
    val note: String = "",
) {
    val bestHold: Double get() = attempts.maxOfOrNull { it.duration } ?: 0.0
    val totalHold: Double get() = attempts.sumOf { it.duration }
    val totalRest: Double get() = attempts.sumOf { it.restBefore ?: 0.0 }
}

/** Una sessione fatta nella scheda Respira, completata o interrotta. */
@Serializable
data class BreathingSession(
    val id: String = newId(),
    val start: Long,
    val end: Long,
    val timerName: String,
    /** Secondi di inspira, trattieni, espira, trattieni. */
    val pattern: List<Int>,
    val plannedCycles: Int,
    val completedCycles: Int,
    /** Secondi di respirazione effettiva, senza conto alla rovescia e pause. */
    val duration: Double,
    val completed: Boolean,
    val tags: List<String> = emptyList(),
    val note: String = "",
) {
    val patternString: String get() = pattern.joinToString("-")
}

// MARK: - Tag

object Tags {
    const val MAX_LENGTH = 30

    /** Toglie spazi in eccesso e doppioni (senza badare a maiuscole e minuscole). */
    fun normalized(tags: List<String>): List<String> {
        val seen = HashSet<String>()
        val result = mutableListOf<String>()
        for (tag in tags) {
            val clean = tag.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.joinToString(" ").take(MAX_LENGTH)
            if (clean.isEmpty() || !seen.add(clean.lowercase())) continue
            result.add(clean)
        }
        return result
    }

    fun contains(tags: List<String>, tag: String): Boolean = tags.any { it.equals(tag, ignoreCase = true) }

    fun sorted(tags: List<String>): List<String> = normalized(tags).sortedWith(String.CASE_INSENSITIVE_ORDER)
}

/** Colori a scelta per i tag. Il nome resta fisso nei dati salvati. */
enum class TagColor(val key: String, val color: Color) {
    MINT("mint", AppColors.Mint),
    CYAN("cyan", AppColors.Cyan),
    AZURE("azure", AppColors.Azure),
    VIOLET("violet", Color(0xFFA78BFA)),
    PINK("pink", Color(0xFFF472B6)),
    CORAL("coral", Color(0xFFFB7185)),
    AMBER("amber", Color(0xFFFBBF24)),
    LIME("lime", Color(0xFFA3E635));

    val title: String
        get() = when (this) {
            MINT -> L("Menta", "Mint")
            CYAN -> L("Ciano", "Cyan")
            AZURE -> L("Azzurro", "Azure")
            VIOLET -> L("Viola", "Violet")
            PINK -> L("Rosa", "Pink")
            CORAL -> L("Corallo", "Coral")
            AMBER -> L("Ambra", "Amber")
            LIME -> "Lime"
        }

    companion object {
        fun from(key: String?): TagColor? = entries.firstOrNull { it.key == key }
    }
}

// MARK: - Archivio sul dispositivo

/**
 * Lo storico vive in file JSON nella memoria privata dell'app: resta solo sul telefono.
 * Apnea e respirazione hanno un file ciascuno. Le liste sono dalla sessione più recente.
 */
class HistoryStore(context: Context) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val apneaFile = File(context.filesDir, "apnea-sessions.json")
    private val breathingFile = File(context.filesDir, "breathing-sessions.json")

    var sessions by mutableStateOf<List<ApneaSession>>(emptyList())
        private set
    var breathingSessions by mutableStateOf<List<BreathingSession>>(emptyList())
        private set
    /** Colore scelto per ogni tag. Chiave: tag in minuscolo. I tag senza colore usano la menta. */
    var tagColors by mutableStateOf<Map<String, TagColor>>(emptyMap())
        private set

    init {
        sessions = read(apneaFile, ListSerializer(ApneaSession.serializer())).sortedByDescending { it.start }
        breathingSessions = read(breathingFile, ListSerializer(BreathingSession.serializer())).sortedByDescending { it.start }
        val raw = Prefs.sp.getString(Prefs.TAG_COLORS, null)
        if (raw != null) {
            runCatching { json.decodeFromString(MapSerializer(String.serializer(), String.serializer()), raw) }
                .getOrNull()?.let { map -> tagColors = map.mapNotNull { (k, v) -> TagColor.from(v)?.let { k to it } }.toMap() }
        }
    }

    private fun <T> read(file: File, serializer: kotlinx.serialization.KSerializer<List<T>>): List<T> =
        if (!file.exists()) emptyList() else runCatching { json.decodeFromString(serializer, file.readText()) }.getOrDefault(emptyList())

    /** Scrittura atomica: prima un file temporaneo, poi la sostituzione. */
    private fun write(file: File, text: String) {
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(text)
        if (!tmp.renameTo(file)) {
            file.writeText(text)
            tmp.delete()
        }
    }

    private fun save() = write(apneaFile, json.encodeToString(ListSerializer(ApneaSession.serializer()), sessions))
    private fun saveBreathing() = write(breathingFile, json.encodeToString(ListSerializer(BreathingSession.serializer()), breathingSessions))
    private fun saveTagColors() {
        Prefs.sp.edit().putString(
            Prefs.TAG_COLORS,
            json.encodeToString(MapSerializer(String.serializer(), String.serializer()), tagColors.mapValues { it.value.key })
        ).apply()
    }

    // Apnea

    val record: Double? get() = sessions.maxOfOrNull { it.bestHold }

    fun session(id: String) = sessions.firstOrNull { it.id == id }

    fun add(session: ApneaSession) {
        sessions = listOf(session) + sessions
        save()
    }

    fun delete(ids: Set<String>) {
        if (ids.isEmpty()) return
        sessions = sessions.filterNot { it.id in ids }
        save()
    }

    // Respirazione

    fun breathingSession(id: String) = breathingSessions.firstOrNull { it.id == id }

    fun addBreathing(session: BreathingSession) {
        breathingSessions = listOf(session) + breathingSessions
        saveBreathing()
    }

    fun deleteBreathing(ids: Set<String>) {
        if (ids.isEmpty()) return
        breathingSessions = breathingSessions.filterNot { it.id in ids }
        saveBreathing()
    }

    /** Cancella tutto lo storico: apnea e respirazione. */
    fun deleteAll() {
        sessions = emptyList()
        breathingSessions = emptyList()
        tagColors = emptyMap()
        save(); saveBreathing(); saveTagColors()
    }

    // Tag (valgono per entrambi i tipi di sessione)

    val allTags: List<String> get() = Tags.sorted(sessions.flatMap { it.tags } + breathingSessions.flatMap { it.tags })

    /** Sostituisce i tag di una sessione, di apnea o di respirazione. */
    fun setTags(tags: List<String>, id: String) {
        val clean = Tags.normalized(tags)
        if (sessions.any { it.id == id }) {
            sessions = sessions.map { if (it.id == id) it.copy(tags = clean) else it }
            save()
        } else if (breathingSessions.any { it.id == id }) {
            breathingSessions = breathingSessions.map { if (it.id == id) it.copy(tags = clean) else it }
            saveBreathing()
        }
    }

    /** Sostituisce la nota di una sessione, di apnea o di respirazione. */
    fun setNote(note: String, id: String) {
        val clean = note.trim()
        if (sessions.any { it.id == id }) {
            sessions = sessions.map { if (it.id == id) it.copy(note = clean) else it }
            save()
        } else if (breathingSessions.any { it.id == id }) {
            breathingSessions = breathingSessions.map { if (it.id == id) it.copy(note = clean) else it }
            saveBreathing()
        }
    }

    /** Aggiunge i tag a più sessioni, lasciando quelli che hanno già. */
    fun addTags(tags: List<String>, ids: Set<String>) {
        if (tags.isEmpty() || ids.isEmpty()) return
        sessions = sessions.map { if (it.id in ids) it.copy(tags = Tags.normalized(it.tags + tags)) else it }
        breathingSessions = breathingSessions.map { if (it.id in ids) it.copy(tags = Tags.normalized(it.tags + tags)) else it }
        save(); saveBreathing()
    }

    /** Toglie un tag da tutte le sessioni. */
    fun removeTagEverywhere(tag: String) {
        fun strip(tags: List<String>) = tags.filterNot { it.equals(tag, ignoreCase = true) }
        sessions = sessions.map { it.copy(tags = strip(it.tags)) }
        breathingSessions = breathingSessions.map { it.copy(tags = strip(it.tags)) }
        tagColors = tagColors - tag.lowercase()
        save(); saveBreathing(); saveTagColors()
    }

    /** Rinomina un tag in tutte le sessioni. Se il nuovo nome esiste già, i due tag diventano uno. */
    fun renameTag(old: String, new: String) {
        val name = Tags.normalized(listOf(new)).firstOrNull() ?: return
        if (name == old) return
        fun rename(tags: List<String>) = Tags.normalized(tags.map { if (it.equals(old, ignoreCase = true)) name else it })
        sessions = sessions.map { it.copy(tags = rename(it.tags)) }
        breathingSessions = breathingSessions.map { it.copy(tags = rename(it.tags)) }
        // Il colore segue il tag, a meno che il nome nuovo non ne abbia già uno.
        val color = tagColors[old.lowercase()]
        var colors = tagColors - old.lowercase()
        if (color != null && colors[name.lowercase()] == null) colors = colors + (name.lowercase() to color)
        tagColors = colors
        save(); saveBreathing(); saveTagColors()
    }

    fun color(tag: String): TagColor = tagColors[tag.lowercase()] ?: TagColor.MINT

    fun setColor(color: TagColor, tag: String) {
        tagColors = if (color == TagColor.MINT) tagColors - tag.lowercase() else tagColors + (tag.lowercase() to color)
        saveTagColors()
    }

    /** Quante sessioni (apnea e respirazione) hanno il tag. */
    fun sessionCount(tag: String): Int =
        sessions.count { Tags.contains(it.tags, tag) } + breathingSessions.count { Tags.contains(it.tags, tag) }
}

// MARK: - Esportazione CSV

/** Cosa esportare: testo del file, nome e testi per la condivisione. */
data class CsvPayload(val text: String, val fileName: String, val subject: String, val body: String)

object CsvExporter {
    private fun formatter(pattern: String) = SimpleDateFormat(pattern, Locale.US)

    /**
     * Il separatore segue le impostazioni del telefono: con la virgola decimale (Italia)
     * i campi sono separati da punto e virgola, così Excel e Fogli aprono il file correttamente.
     */
    private class Format {
        val decimal = DecimalFormatSymbols.getInstance(Locale.getDefault()).decimalSeparator
        val separator = if (decimal == ',') ";" else ","
        private val stampFormat = formatter("yyyy-MM-dd HH:mm:ss")

        fun stamp(millis: Long): String = stampFormat.format(Date(millis))

        fun number(value: Double?, digits: Int): String =
            value?.let { String.format(Locale.US, "%.${digits}f", it).replace('.', decimal) } ?: ""

        /** I tag vanno in un solo campo, separati da " | ". */
        fun tags(tags: List<String>) = field(tags.joinToString(" | "))

        fun field(text: String): String =
            if (text.contains(separator) || text.contains('"') || text.contains('\n')) "\"" + text.replace("\"", "\"\"") + "\"" else text

        fun line(fields: List<String>) = fields.joinToString(separator)
    }

    private fun fileStamp(millis: Long) = formatter("yyyy-MM-dd_HHmm").format(Date(millis))

    fun apnea(sessions: List<ApneaSession>): CsvPayload {
        val name = if (sessions.size == 1) "apnea_" + fileStamp(sessions[0].start)
        else L("apnea_storico_", "apnea_history_") + fileStamp(System.currentTimeMillis())
        val body = if (sessions.size == 1) L("In allegato i dati di una sessione di apnea in formato CSV.", "Attached is the data from one breath-hold session in CSV format.")
        else L("In allegato i dati di ${sessions.size} sessioni di apnea in formato CSV.", "Attached is the data from ${sessions.size} breath-hold sessions in CSV format.")
        return CsvPayload(apneaCsv(sessions), "$name.csv", L("Sessioni di apnea", "Breath-hold sessions"), body)
    }

    /** Una riga per ogni tentativo. */
    fun apneaCsv(sessions: List<ApneaSession>): String {
        val f = Format()
        val lines = mutableListOf(f.line(listOf(
            L("sessione", "session"), L("tipo", "type"), L("numero", "number"), L("data_ora", "date_time"), L("valore", "value"), L("unita", "unit"),
            L("superato_precedente", "beat_previous"), L("recupero_prima_s", "rest_before_s"), "tag", L("nota", "note")
        )))
        for (session in sessions.sortedBy { it.start }) {
            val label = f.stamp(session.start)
            val tags = f.tags(session.tags)
            val note = f.field(session.note)
            session.attempts.forEachIndexed { index, attempt ->
                lines += f.line(listOf(
                    label, L("apnea", "breath_hold"), "${index + 1}", f.stamp(attempt.start),
                    f.number(attempt.duration, 1), "s", if (attempt.beatPrevious) L("si", "yes") else "no",
                    f.number(attempt.restBefore, 1), tags, note
                ))
            }
        }
        return lines.joinToString("\r\n") + "\r\n"
    }

    fun breathing(sessions: List<BreathingSession>): CsvPayload {
        val name = if (sessions.size == 1) L("respirazione_", "breathing_") + fileStamp(sessions[0].start)
        else L("respirazione_storico_", "breathing_history_") + fileStamp(System.currentTimeMillis())
        val body = if (sessions.size == 1) L("In allegato i dati di una sessione di respirazione in formato CSV.", "Attached is the data from one breathing session in CSV format.")
        else L("In allegato i dati di ${sessions.size} sessioni di respirazione in formato CSV.", "Attached is the data from ${sessions.size} breathing sessions in CSV format.")
        return CsvPayload(breathingCsv(sessions), "$name.csv", L("Sessioni di respirazione", "Breathing sessions"), body)
    }

    /** Una riga per ogni sessione. */
    fun breathingCsv(sessions: List<BreathingSession>): String {
        val f = Format()
        val lines = mutableListOf(f.line(listOf(
            L("sessione", "session"), L("tipo", "type"), L("numero", "number"), L("data_ora", "date_time"), L("valore", "value"), L("unita", "unit"),
            "timer", L("schema_s", "pattern_s"), L("cicli_fatti", "cycles_done"), L("cicli_previsti", "cycles_planned"), L("completata", "completed"),
            "tag", L("nota", "note")
        )))
        for (session in sessions.sortedBy { it.start }) {
            val label = f.stamp(session.start)
            lines += f.line(listOf(
                label, L("sessione", "session"), "1", label, f.number(session.duration, 0), "s",
                f.field(session.timerName), session.patternString, "${session.completedCycles}", "${session.plannedCycles}",
                if (session.completed) L("si", "yes") else "no", f.tags(session.tags), f.field(session.note)
            ))
        }
        return lines.joinToString("\r\n") + "\r\n"
    }
}
