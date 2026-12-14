package io.github.negrimatteo.letsbreathe

import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import java.io.File
import java.time.Instant
import java.time.ZoneId

// MARK: - Esportazione (salva in un file, condividi)

/** Condivide il CSV con un'altra app (email, Drive, messaggi...). Il file passa da una cartella temporanea dell'app. */
fun shareCsv(context: Context, payload: CsvPayload) {
    val dir = File(context.cacheDir, "exports").apply { mkdirs() }
    dir.listFiles()?.forEach { it.delete() }
    val file = File(dir, payload.fileName).apply { writeText(payload.text) }
    val uri = FileProvider.getUriForFile(context, context.packageName + ".files", file)
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/csv"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, payload.subject)
        putExtra(Intent.EXTRA_TEXT, payload.body)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(send, L("Condividi il CSV", "Share CSV")))
}

/** Menu di esportazione: salva il CSV in un file o condividilo. Il CSV si prepara solo quando serve. */
@Composable
fun ExportMenu(enabled: Boolean, payload: () -> CsvPayload) {
    val context = LocalContext.current
    var open by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf<CsvPayload?>(null) }
    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        val p = pending
        if (uri != null && p != null) {
            context.contentResolver.openOutputStream(uri)?.use { it.write(p.text.toByteArray()) }
        }
        pending = null
    }
    Box {
        IconButton(onClick = { open = true }, enabled = enabled) {
            Icon(Icons.Filled.Share, L("Esporta in CSV", "Export as CSV"), tint = if (enabled) AppColors.Mint else Color.White.copy(alpha = 0.3f))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text(L("Salva il CSV in un file", "Save CSV to a file")) },
                leadingIcon = { Icon(Icons.Filled.Folder, null) },
                onClick = {
                    open = false
                    val p = payload()
                    pending = p
                    saver.launch(p.fileName)
                }
            )
            DropdownMenuItem(
                text = { Text(L("Condividi il CSV (email, Drive...)", "Share CSV (email, Drive...)")) },
                leadingIcon = { Icon(Icons.Filled.Share, null) },
                onClick = {
                    open = false
                    shareCsv(context, payload())
                }
            )
        }
    }
}

// MARK: - Storico

private enum class Kind { APNEA, BREATHING }

@Composable
fun HistoryScreen(vm: AppViewModel) {
    val store = vm.store
    var kind by remember { mutableStateOf(if (Prefs.sp.getString(Prefs.HISTORY_KIND, "apnea") == "breathing") Kind.BREATHING else Kind.APNEA) }
    var tagFilter by remember { mutableStateOf<String?>(null) }
    var selecting by remember { mutableStateOf(false) }
    var selection by remember { mutableStateOf(setOf<String>()) }
    var pendingDelete by remember { mutableStateOf<String?>(null) }
    var confirmBatchDelete by remember { mutableStateOf(false) }
    var tagEditor by remember { mutableStateOf<TagEditorRequest?>(null) }
    var detail by remember { mutableStateOf<String?>(null) }

    // Liste calcolate solo quando cambiano i dati o il filtro, non a ogni ridisegno.
    val allApnea = store.sessions
    val allBreathing = store.breathingSessions
    val apnea = remember(allApnea, tagFilter) { allApnea.filter { s -> tagFilter?.let { Tags.contains(s.tags, it) } ?: true } }
    val breathing = remember(allBreathing, tagFilter) { allBreathing.filter { s -> tagFilter?.let { Tags.contains(s.tags, it) } ?: true } }
    val hasAny = if (kind == Kind.APNEA) allApnea.isNotEmpty() else allBreathing.isNotEmpty()
    val kindTags = remember(kind, allApnea, allBreathing) {
        Tags.sorted(if (kind == Kind.APNEA) allApnea.flatMap { it.tags } else allBreathing.flatMap { it.tags })
    }
    val visibleIds = remember(kind, apnea, breathing) { if (kind == Kind.APNEA) apnea.map { it.id } else breathing.map { it.id } }
    val allSelected = visibleIds.isNotEmpty() && selection.containsAll(visibleIds)

    // Il tag del filtro è stato tolto da tutte le sessioni.
    LaunchedEffect(kindTags) { tagFilter?.let { if (!Tags.contains(kindTags, it)) tagFilter = null } }

    fun setKind(k: Kind) {
        kind = k
        Prefs.sp.edit().putString(Prefs.HISTORY_KIND, if (k == Kind.BREATHING) "breathing" else "apnea").apply()
        tagFilter = null
        selection = emptySet()
        selecting = false
    }
    fun delete(ids: Set<String>) = if (kind == Kind.APNEA) store.delete(ids) else store.deleteBreathing(ids)

    // Si esporta ciò che si vede: con il filtro solo le sessioni con quel tag, in selezione solo quelle selezionate.
    val exportPayload = {
        if (kind == Kind.APNEA) CsvExporter.apnea(if (selecting) apnea.filter { it.id in selection } else apnea)
        else CsvExporter.breathing(if (selecting) breathing.filter { it.id in selection } else breathing)
    }

    val openDetail = detail
    if (openDetail != null) {
        val a = store.session(openDetail)
        val b = store.breathingSession(openDetail)
        Box(Modifier.fillMaxSize()) {
            AppBackground()
            when {
                a != null -> ApneaDetail(store, a, onBack = { detail = null }, onEditTags = { tagEditor = TagEditorRequest.single(a.id, a.tags) })
                b != null -> BreathingDetail(store, b, onBack = { detail = null }, onEditTags = { tagEditor = TagEditorRequest.single(b.id, b.tags) })
                else -> SubPage(L("Sessione", "Session"), onBack = { detail = null }) { CenteredText(L("Sessione non trovata", "Session not found")) }
            }
        }
        tagEditor?.let { TagEditorSheet(store, it) { tagEditor = null } }
        return
    }

    if (selecting) BackHandler { selecting = false; selection = emptySet() }

    Box(Modifier.fillMaxSize()) {
        AppBackground()
        Column(Modifier.fillMaxSize()) {
            // Barra in cima: Seleziona/Fine ed esportazione
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                if (visibleIds.isNotEmpty() || selecting) {
                    TextButton(onClick = { selecting = !selecting; if (!selecting) selection = emptySet() }) {
                        Text(if (selecting) L("Fine", "Done") else L("Seleziona", "Select"), color = AppColors.Mint, fontSize = 16.sp)
                    }
                }
                Spacer(Modifier.weight(1f))
                ExportMenu(enabled = if (selecting) selection.isNotEmpty() else visibleIds.isNotEmpty(), payload = exportPayload)
            }
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item { ScreenTitle(L("Storico", "History")) }
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                            listOf(Kind.APNEA to "Apnea", Kind.BREATHING to L("Respirazione", "Breathing")).forEachIndexed { i, (k, label) ->
                                SegmentedButton(
                                    selected = kind == k, onClick = { setKind(k) }, enabled = !selecting,
                                    shape = SegmentedButtonDefaults.itemShape(i, 2),
                                    colors = SegmentedButtonDefaults.colors(activeContainerColor = AppColors.Mint.copy(alpha = 0.2f), activeContentColor = Color.White,
                                        inactiveContainerColor = AppColors.Card, inactiveContentColor = Color.White.copy(alpha = 0.8f))
                                ) { Text(label) }
                            }
                        }
                        if (kindTags.isNotEmpty()) TagFilterBar(store, kindTags, tagFilter) { tagFilter = it }
                    }
                }
                when {
                    !hasAny -> item { EmptyHistory(kind == Kind.APNEA) }
                    visibleIds.isEmpty() -> item {
                        Column(Modifier.fillMaxWidth().padding(vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(L("Nessuna sessione con questo tag", "No sessions with this tag"), color = Color.White, fontWeight = FontWeight.SemiBold)
                            TextButton(onClick = { tagFilter = null }) { Text(L("Mostra tutte", "Show all"), color = AppColors.Mint) }
                        }
                    }
                    kind == Kind.APNEA -> {
                        if (!selecting) {
                            item {
                                StatRow {
                                    StatTile(L("Sessioni", "Sessions"), "${apnea.size}", Modifier.weight(1f))
                                    StatTile("Record", (apnea.maxOfOrNull { it.bestHold } ?: 0.0).stopwatchString(), Modifier.weight(1f), tint = AppColors.Mint)
                                    StatTile(L("Apnea totale", "Total apnea"), apnea.sumOf { it.totalHold }.toInt().clockString(), Modifier.weight(1f), tint = AppColors.Cyan)
                                }
                            }
                            item {
                                DetailCard(L("Miglior tempo per sessione", "Best time per session")) {
                                    if (apnea.size > 1) {
                                        LineChart(apnea.reversed().map { it.start.toDouble() to it.bestHold }, AppColors.Mint,
                                            xLabel = { formatDayMonth(it.toLong()) }, yLabel = { "${Math.round(it)}s" })
                                    } else {
                                        Caption(L("Il grafico dell'andamento compare dalla seconda sessione.", "The progress chart appears from your second session."))
                                    }
                                }
                            }
                        }
                        item { SectionHeader(L("Sessioni", "Sessions")) }
                        items(apnea, key = { it.id }) { s ->
                            SessionRow(store, s.id, s.tags, s.note.isNotEmpty(), selecting, s.id in selection,
                                onOpen = { detail = s.id },
                                onToggle = { selection = if (s.id in selection) selection - s.id else selection + s.id },
                                onTags = { tagEditor = TagEditorRequest.single(s.id, s.tags) },
                                onDelete = { pendingDelete = s.id }) {
                                RowLine(formatDateTime(s.start), L("${s.attempts.size} tent.", "${s.attempts.size} att."), s.bestHold.stopwatchString(), AppColors.Mint)
                            }
                        }
                        item { SectionFooter(listFooter(selecting)) }
                    }
                    else -> {
                        if (!selecting) {
                            item {
                                StatRow {
                                    StatTile(L("Sessioni", "Sessions"), "${breathing.size}", Modifier.weight(1f))
                                    StatTile(L("Tempo totale", "Total time"), breathing.sumOf { it.duration }.toInt().clockString(), Modifier.weight(1f), tint = AppColors.Mint)
                                    StatTile(L("Completate", "Completed"), "${breathing.count { it.completed }}", Modifier.weight(1f), tint = AppColors.Azure)
                                }
                            }
                            item {
                                DetailCard(L("Minuti al giorno", "Minutes per day")) {
                                    if (breathing.size > 1) {
                                        val zone = ZoneId.systemDefault()
                                        val days = breathing.groupBy { Instant.ofEpochMilli(it.start).atZone(zone).toLocalDate() }
                                            .toSortedMap().entries.toList().takeLast(14)
                                        BarChart(
                                            values = days.map { e -> e.value.sumOf { it.duration } / 60 },
                                            labels = days.map { formatDayMonth(it.key.atStartOfDay(zone).toInstant().toEpochMilli()) },
                                            colors = listOf(AppColors.Mint), gradient = androidx.compose.ui.graphics.Brush.verticalGradient(listOf(AppColors.Mint, AppColors.Cyan)),
                                            height = 160.dp, yLabel = { "${Math.round(it)}" }
                                        )
                                        Caption(L("Ultimi 14 giorni con almeno una sessione.", "Last 14 days with at least one session."))
                                    } else {
                                        Caption(L("Il grafico compare dalla seconda sessione.", "The chart appears from your second session."))
                                    }
                                }
                            }
                        }
                        item { SectionHeader(L("Sessioni", "Sessions")) }
                        items(breathing, key = { it.id }) { s ->
                            SessionRow(store, s.id, s.tags, s.note.isNotEmpty(), selecting, s.id in selection,
                                onOpen = { detail = s.id },
                                onToggle = { selection = if (s.id in selection) selection - s.id else selection + s.id },
                                onTags = { tagEditor = TagEditorRequest.single(s.id, s.tags) },
                                onDelete = { pendingDelete = s.id }) {
                                RowLine(formatDateTime(s.start), s.timerName, s.duration.toInt().clockString(),
                                    if (s.completed) AppColors.Mint else Color.White.copy(alpha = 0.7f))
                            }
                        }
                        item { SectionFooter(listFooter(selecting)) }
                    }
                }
            }
            if (selecting) {
                // Barra che compare in fondo durante la selezione.
                HorizontalDivider(color = AppColors.Stroke)
                Row(Modifier.fillMaxWidth().background(Color(0xE60B1B2A)).padding(start = 6.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { selection = if (allSelected) emptySet() else visibleIds.toSet() }) {
                        Text(if (allSelected) L("Deseleziona tutto", "Deselect all") else L("Seleziona tutto", "Select all"), color = AppColors.Mint, fontWeight = FontWeight.SemiBold)
                    }
                    Spacer(Modifier.weight(1f))
                    Text(when (selection.size) {
                        0 -> L("Nessuna selezionata", "None selected")
                        1 -> L("1 selezionata", "1 selected")
                        else -> L("${selection.size} selezionate", "${selection.size} selected")
                    }, color = Color.White.copy(alpha = 0.65f), fontSize = 13.sp)
                    IconButton(onClick = { tagEditor = TagEditorRequest.batch(selection) }, enabled = selection.isNotEmpty()) {
                        Icon(Icons.AutoMirrored.Outlined.Label, L("Aggiungi tag alle sessioni selezionate", "Add tags to selected sessions"),
                            tint = if (selection.isEmpty()) Color.White.copy(alpha = 0.3f) else AppColors.Mint)
                    }
                    IconButton(onClick = { confirmBatchDelete = true }, enabled = selection.isNotEmpty()) {
                        Icon(Icons.Filled.Delete, L("Elimina le sessioni selezionate", "Delete selected sessions"),
                            tint = if (selection.isEmpty()) Color.White.copy(alpha = 0.3f) else AppColors.Stop)
                    }
                }
            }
        }
    }

    tagEditor?.let { TagEditorSheet(store, it) { tagEditor = null } }
    pendingDelete?.let { id ->
        ConfirmDialog(
            L("Eliminare questa sessione?", "Delete this session?"),
            L("I dati della sessione vengono rimossi dal telefono e l'azione non si può annullare.", "The session data will be removed from this phone. This can't be undone."),
            L("Elimina", "Delete"), onConfirm = { delete(setOf(id)) }, onDismiss = { pendingDelete = null }
        )
    }
    if (confirmBatchDelete) {
        ConfirmDialog(
            if (selection.size == 1) L("Eliminare la sessione selezionata?", "Delete the selected session?") else L("Eliminare ${selection.size} sessioni?", "Delete ${selection.size} sessions?"),
            L("I dati vengono rimossi dal telefono e l'azione non si può annullare.", "The data will be removed from this phone. This can't be undone."),
            L("Elimina", "Delete"),
            onConfirm = {
                delete(selection)
                selection = emptySet()
                val left = if (kind == Kind.APNEA) store.sessions else store.breathingSessions
                if (left.isEmpty()) selecting = false
            },
            onDismiss = { confirmBatchDelete = false }
        )
    }
}

private fun listFooter(selecting: Boolean) =
    if (selecting) L("Tocca le sessioni, poi usa i pulsanti in basso per aggiungere tag o eliminarle.", "Tap sessions, then use the buttons below to add tags or delete them.")
    else L("I dati restano solo su questo telefono. Tocca una sessione per i dettagli, usa ⋮ per i tag o per eliminarla.", "Data stays on this phone only. Tap a session for details, use ⋮ for tags or to delete it.")

@Composable
private fun EmptyHistory(apnea: Boolean) {
    Column(Modifier.fillMaxWidth().padding(vertical = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(if (apnea) AppIcons.apnea else AppIcons.breathe, null, tint = AppColors.Mint, modifier = Modifier.size(48.dp))
        Spacer(Modifier.height(14.dp))
        Text(L("Ancora nessuna sessione", "No sessions yet"), color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        CenteredText(
            if (apnea) L("Fai una sessione nella scheda Apnea: i tempi compaiono qui.", "Do a session in the Apnea tab: your times will appear here.")
            else L("Fai una sessione nella scheda Respira: la durata compare qui. Si salvano anche quelle interrotte, se durano almeno 20 secondi.",
                "Do a session in the Breathe tab: its duration will appear here. Stopped sessions are saved too, if they last at least 20 seconds.")
        )
    }
}

@Composable
private fun RowLine(date: String, middle: String, value: String, valueColor: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(date, color = Color.White, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Text(middle, color = Color.White.copy(alpha = 0.75f), fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.width(78.dp), textAlign = TextAlign.End)
        Text(value, color = valueColor, fontSize = 15.sp, style = tabular, modifier = Modifier.width(66.dp), textAlign = TextAlign.End)
    }
}

/** Riga dell'elenco: apre il dettaglio, oppure si seleziona in modalità selezione. */
@Composable
private fun SessionRow(
    store: HistoryStore, id: String, tags: List<String>, hasNote: Boolean,
    selecting: Boolean, selected: Boolean,
    onOpen: () -> Unit, onToggle: () -> Unit, onTags: () -> Unit, onDelete: () -> Unit,
    content: @Composable () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(AppColors.Card)
            .clickable { if (selecting) onToggle() else onOpen() }
            .padding(start = 14.dp, end = 2.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (selecting) {
            Icon(if (selected) Icons.Filled.CheckCircle else Icons.Outlined.Circle, null,
                tint = if (selected) AppColors.Mint else Color.White.copy(alpha = 0.35f))
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f).padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            content()
            TagLine(store, tags, hasNote)
        }
        if (!selecting) {
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, L("Azioni", "Actions"), tint = Color.White.copy(alpha = 0.6f)) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("Tag") }, leadingIcon = { Icon(Icons.AutoMirrored.Outlined.Label, null) }, onClick = { menu = false; onTags() })
                    DropdownMenuItem(text = { Text(L("Elimina", "Delete"), color = AppColors.Stop) }, leadingIcon = { Icon(Icons.Filled.Delete, null, tint = AppColors.Stop) },
                        onClick = { menu = false; onDelete() })
                }
            }
        }
    }
}

// MARK: - Dettagli

@Composable
private fun ApneaDetail(store: HistoryStore, session: ApneaSession, onBack: () -> Unit, onEditTags: () -> Unit) {
    SubPage(formatDateTime(session.start), onBack, actions = { ExportMenu(true) { CsvExporter.apnea(listOf(session)) } }) {
        StatRow {
            StatTile(L("Tentativi", "Attempts"), "${session.attempts.size}", Modifier.weight(1f))
            StatTile(L("Migliore", "Best"), session.bestHold.stopwatchString(), Modifier.weight(1f), tint = AppColors.Mint)
            StatTile(L("Recupero", "Recovery"), session.totalRest.toInt().clockString(), Modifier.weight(1f), tint = AppColors.Cobalt)
        }
        TagCard(store, session.tags, onEditTags)
        NoteCard(store, session.id, session.note)
        DetailCard(L("Tempi di apnea", "Breath-hold times")) {
            BarChart(
                values = session.attempts.map { it.duration },
                labels = session.attempts.indices.map { "${it + 1}" },
                colors = session.attempts.map { if (it.beatPrevious) AppColors.Mint else AppColors.Azure },
                yLabel = { "${Math.round(it)}s" }
            )
            Caption(L("In verde i tentativi che hanno superato il precedente.", "Attempts that beat the previous one are shown in green."))
        }
        DetailCard(L("Tabella dei tentativi", "Attempts table")) {
            Row {
                listOf(L("N.", "No."), L("Recupero", "Rest"), L("Durata", "Duration"), L("Ora", "Time")).forEach {
                    Text(it, color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp, modifier = Modifier.weight(1f), textAlign = TextAlign.End)
                }
            }
            session.attempts.forEachIndexed { index, attempt ->
                Row {
                    Text("${index + 1}", color = Color.White, style = tabular, modifier = Modifier.weight(1f), textAlign = TextAlign.End)
                    Text(attempt.restBefore?.let { Math.round(it).toInt().clockString() } ?: "-", color = AppColors.Cobalt, style = tabular,
                        modifier = Modifier.weight(1f), textAlign = TextAlign.End)
                    Text(attempt.duration.stopwatchString(), color = if (attempt.beatPrevious) AppColors.Mint else Color.White, style = tabular,
                        modifier = Modifier.weight(1f), textAlign = TextAlign.End)
                    Text(formatTime(attempt.start), color = Color.White.copy(alpha = 0.8f), style = tabular, modifier = Modifier.weight(1f), textAlign = TextAlign.End)
                }
            }
            Caption(L("Recupero: riposo prima del tentativo.", "Rest: recovery before the attempt."))
        }
    }
}

@Composable
private fun BreathingDetail(store: HistoryStore, session: BreathingSession, onBack: () -> Unit, onEditTags: () -> Unit) {
    SubPage(formatDateTime(session.start), onBack, actions = { ExportMenu(true) { CsvExporter.breathing(listOf(session)) } }) {
        StatRow {
            StatTile(L("Durata", "Duration"), session.duration.toInt().clockString(), Modifier.weight(1f), tint = AppColors.Mint)
            StatTile(L("Cicli", "Cycles"), "${session.completedCycles}/${session.plannedCycles}", Modifier.weight(1f))
        }
        TagCard(store, session.tags, onEditTags)
        NoteCard(store, session.id, session.note)
        DetailCard("Timer") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(session.timerName, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Icon(if (session.completed) Icons.Filled.Verified else Icons.Filled.StopCircle, null,
                    tint = if (session.completed) AppColors.Mint else Color.White.copy(alpha = 0.7f), modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (session.completed) L("Completata", "Completed") else L("Interrotta", "Stopped"),
                    color = if (session.completed) AppColors.Mint else Color.White.copy(alpha = 0.7f), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BreathingAction.entries.forEachIndexed { index, action ->
                    val seconds = session.pattern.getOrElse(index) { 0 }
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(Color.White.copy(alpha = 0.05f)).padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("${seconds}s", color = if (seconds > 0) action.color else Color.White.copy(alpha = 0.35f), fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold, style = tabular)
                        Text(action.shortTitle, color = Color.White.copy(alpha = 0.65f), fontSize = 11.sp, maxLines = 1)
                    }
                }
            }
            Caption(L("Iniziata alle ${formatTime(session.start)}, finita alle ${formatTime(session.end)}. La durata non conta pause e conto alla rovescia.",
                "Started at ${formatTime(session.start)}, ended at ${formatTime(session.end)}. Duration excludes pauses and the countdown."))
        }
    }
}

