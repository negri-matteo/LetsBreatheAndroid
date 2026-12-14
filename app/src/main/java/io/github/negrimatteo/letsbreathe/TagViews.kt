package io.github.negrimatteo.letsbreathe

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.StickyNote2
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Tag delle sessioni: etichette libere (es. "mattina", "gara") per organizzare lo storico.
// Valgono per le sessioni di apnea e di respirazione.

/** Un tag come piccola capsula, nel suo colore. */
@Composable
fun TagChip(tag: String, color: Color = AppColors.Mint, selected: Boolean = false, modifier: Modifier = Modifier) {
    Text(
        tag,
        color = if (selected) AppColors.Ink else color,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        modifier = modifier
            .clip(CircleShape)
            .background(color.copy(alpha = if (selected) 1f else 0.14f))
            .border(1.dp, color.copy(alpha = if (selected) 0f else 0.35f), CircleShape)
            .padding(horizontal = 10.dp, vertical = 5.dp)
    )
}

/** Riga compatta sotto le sessioni dell'elenco: un pallino colorato per ogni tag, più l'icona della nota. */
@Composable
fun TagLine(store: HistoryStore, tags: List<String>, hasNote: Boolean) {
    if (tags.isEmpty() && !hasNote) return
    Row(
        Modifier.semantics {
            contentDescription = (if (hasNote) L("Con nota. ", "Has a note. ") else "") +
                (if (tags.isEmpty()) "" else L("Tag: ", "Tags: ") + tags.joinToString(", "))
        },
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (hasNote) Icon(Icons.AutoMirrored.Outlined.StickyNote2, null, tint = Color.White.copy(alpha = 0.6f), modifier = Modifier.size(13.dp))
        tags.forEach { tag ->
            val c = store.color(tag).color
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(c))
                Spacer(Modifier.width(4.dp))
                Text(tag, color = c.copy(alpha = 0.9f), fontSize = 11.sp, fontWeight = FontWeight.Medium, maxLines = 1)
            }
        }
    }
}

/** Scheda "Tag" nel dettaglio di una sessione. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TagCard(store: HistoryStore, tags: List<String>, onEdit: () -> Unit) {
    DetailCard("Tag", trailing = {
        TextButton(onClick = onEdit) {
            Text(if (tags.isEmpty()) L("Aggiungi", "Add") else L("Modifica", "Edit"), color = AppColors.Mint, fontWeight = FontWeight.SemiBold)
        }
    }) {
        if (tags.isEmpty()) {
            Text(L("Nessun tag. Aggiungine uno per ritrovare la sessione con il filtro dello storico.",
                "No tags. Add one to find this session with the history filter."), color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp)
        } else {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                tags.forEach { TagChip(it, store.color(it).color) }
            }
        }
    }
}

/** Filtro dello storico: "Tutti" più un tag alla volta. */
@Composable
fun TagFilterBar(store: HistoryStore, tags: List<String>, selection: String?, onSelect: (String?) -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        TagChip(L("Tutti", "All"), AppColors.Mint, selection == null, Modifier.clickable { onSelect(null) })
        tags.forEach { tag ->
            val on = selection?.equals(tag, ignoreCase = true) == true
            TagChip(tag, store.color(tag).color, on, Modifier.clickable { onSelect(tag) }.semantics { selected = on })
        }
    }
}

/** Cerchi colorati per scegliere il colore di un tag. */
@Composable
fun TagColorPicker(selection: TagColor, size: Dp = 40.dp, onSelect: (TagColor) -> Unit) {
    val rows = if (size >= 36.dp) TagColor.entries.chunked(4) else listOf(TagColor.entries)
    Column(verticalArrangement = Arrangement.spacedBy(size * 0.35f)) {
        rows.forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                row.forEach { option ->
                    val on = option == selection
                    Box(
                        Modifier.size(size + 6.dp).clip(CircleShape)
                            .border(2.dp, if (on) Color.White.copy(alpha = 0.9f) else Color.Transparent, CircleShape)
                            .clickable { onSelect(option) }
                            .semantics { contentDescription = option.title; selected = on },
                        contentAlignment = Alignment.Center
                    ) {
                        Box(Modifier.size(size).clip(CircleShape).background(option.color), contentAlignment = Alignment.Center) {
                            if (on) Icon(Icons.Filled.Check, null, tint = AppColors.Ink, modifier = Modifier.size(size * 0.5f))
                        }
                    }
                }
            }
        }
    }
}

// MARK: - Modifica di nome e colore

/** Rinomina un tag, ne cambia il colore o lo elimina da tutte le sessioni. onFinish riceve il nome finale, o null se eliminato. */
@Composable
fun TagSettingsSheet(store: HistoryStore, tag: String, onDismiss: () -> Unit, onFinish: (String?) -> Unit = {}) {
    var name by remember { mutableStateOf(tag) }
    var color by remember { mutableStateOf(store.color(tag)) }
    val clean = Tags.normalized(listOf(name)).firstOrNull() ?: ""
    // Il nuovo nome è già usato da un altro tag: i due verranno uniti.
    val mergesInto = if (clean.isNotEmpty() && !clean.equals(tag, ignoreCase = true)) store.allTags.firstOrNull { it.equals(clean, ignoreCase = true) } else null

    FullScreenSheet(
        title = L("Modifica tag", "Edit tag"),
        onCancel = onDismiss,
        confirmLabel = L("Salva", "Save"),
        confirmEnabled = clean.isNotEmpty(),
        onConfirm = {
            val target = mergesInto ?: clean
            store.renameTag(tag, target)
            store.setColor(color, target)
            onFinish(target)
            onDismiss()
        }
    ) {
        SectionHeader(L("Nome", "Name"))
        OutlinedTextField(name, { name = it.take(Tags.MAX_LENGTH) }, singleLine = true, colors = fieldColors(), modifier = Modifier.fillMaxWidth(),
            placeholder = { Text(L("Nome del tag", "Tag name")) })
        SectionFooter(
            if (mergesInto != null) L("Esiste già il tag \"$mergesInto\": le sessioni dei due tag verranno unite.", "The tag \"$mergesInto\" already exists: the sessions of both tags will be merged.")
            else L("Il nome cambia in tutte le sessioni che hanno questo tag.", "The name changes in every session with this tag.")
        )

        SectionHeader(L("Colore", "Color"))
        CardGroup {
            Box(Modifier.padding(12.dp)) { TagColorPicker(color) { color = it } }
            HorizontalDivider(color = AppColors.Stroke)
            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(L("Anteprima", "Preview"), color = Color.White.copy(alpha = 0.7f), modifier = Modifier.weight(1f))
                TagChip(clean.ifEmpty { tag }, color.color)
            }
        }

        CardGroup {
            ListRow(L("Elimina il tag", "Delete tag"), icon = Icons.Filled.Delete, tint = AppColors.Stop, onClick = {
                store.removeTagEverywhere(tag)
                onFinish(null)
                onDismiss()
            })
        }
        val count = store.sessionCount(tag)
        SectionFooter(
            if (count == 1) L("Usato in 1 sessione. Eliminandolo la sessione resta, perde solo il tag.", "Used in 1 session. Deleting it keeps the session; it only loses the tag.")
            else L("Usato in $count sessioni. Eliminandolo le sessioni restano, perdono solo il tag.", "Used in $count sessions. Deleting it keeps the sessions; they only lose the tag.")
        )
    }
}

/** Elenco di tutti i tag, dalle Info: per rinominarli, cambiarne il colore o eliminarli. */
@Composable
fun TagManagerPage(store: HistoryStore, onBack: () -> Unit) {
    var editing by remember { mutableStateOf<String?>(null) }
    var pendingDelete by remember { mutableStateOf<String?>(null) }
    val tags = store.allTags
    SubPage("Tag", onBack) {
        if (tags.isEmpty()) {
            Column(Modifier.fillMaxWidth().padding(vertical = 30.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.AutoMirrored.Outlined.Label, null, tint = AppColors.Mint, modifier = Modifier.size(40.dp))
                Spacer(Modifier.height(10.dp))
                Text(L("Ancora nessun tag", "No tags yet"), color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
                Spacer(Modifier.height(6.dp))
                CenteredText(L("Aggiungi i tag alle sessioni dallo Storico: qui potrai rinominarli, cambiarne il colore o eliminarli.",
                    "Add tags to sessions from History: here you can rename them, change their color or delete them."), size = 13)
            }
        } else {
            CardGroup {
                tags.forEach { tag ->
                    Row(
                        Modifier.fillMaxWidth().clickable { editing = tag }.padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(Modifier.size(14.dp).clip(CircleShape).background(store.color(tag).color))
                        Spacer(Modifier.width(12.dp))
                        Text(tag, color = Color.White, fontSize = 16.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${store.sessionCount(tag)}", color = Color.White.copy(alpha = 0.5f), style = tabular)
                        IconButton(onClick = { pendingDelete = tag }) {
                            Icon(Icons.Filled.Delete, L("Elimina $tag", "Delete $tag"), tint = Color.White.copy(alpha = 0.45f))
                        }
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Color.White.copy(alpha = 0.3f))
                    }
                }
            }
            SectionFooter(L("Il numero indica quante sessioni hanno il tag. Tocca un tag per rinominarlo o cambiarne il colore.",
                "The number shows how many sessions have the tag. Tap a tag to rename it or change its color."))
        }
    }
    editing?.let { TagSettingsSheet(store, it, onDismiss = { editing = null }) }
    pendingDelete?.let { tag ->
        ConfirmDialog(
            L("Eliminare il tag «$tag»?", "Delete the tag “$tag”?"),
            L("Le sessioni restano, perdono solo il tag.", "Sessions are kept; they only lose the tag."),
            L("Elimina", "Delete"), onConfirm = { store.removeTagEverywhere(tag) }, onDismiss = { pendingDelete = null }
        )
    }
}

// MARK: - Scelta dei tag di una sessione

/** Richiesta di modificare i tag: di una sessione (sostituzione) o di più sessioni (aggiunta). */
data class TagEditorRequest(val sessionIds: Set<String>, val initial: List<String>, val addOnly: Boolean) {
    companion object {
        fun single(id: String, tags: List<String>) = TagEditorRequest(setOf(id), tags, false)
        fun batch(ids: Set<String>) = TagEditorRequest(ids, emptyList(), true)
    }
}

@Composable
fun TagEditorSheet(store: HistoryStore, request: TagEditorRequest, onDismiss: () -> Unit) {
    val selected = remember { mutableStateListOf<String>().apply { addAll(request.initial) } }
    val created = remember { mutableStateListOf<String>() }
    /** Colori dei tag creati qui, salvati solo con "Fine". */
    val createdColors = remember { mutableStateMapOf<String, TagColor>() }
    var newTag by remember { mutableStateOf("") }
    var newColor by remember { mutableStateOf(TagColor.MINT) }
    var editing by remember { mutableStateOf<String?>(null) }

    val options = Tags.sorted(store.allTags + created + selected)
    val cleanNew = Tags.normalized(listOf(newTag)).firstOrNull() ?: ""
    val count = request.sessionIds.size

    fun colorOf(tag: String) = createdColors.entries.firstOrNull { it.key.equals(tag, ignoreCase = true) }?.value ?: store.color(tag)
    fun addNewTag() {
        val tag = cleanNew
        if (tag.isEmpty()) return
        if (!Tags.contains(options, tag)) {
            created.add(tag)
            createdColors[tag] = newColor
        }
        if (!Tags.contains(selected, tag)) selected.add(tag)
        newTag = ""
    }
    fun toggle(tag: String) {
        if (Tags.contains(selected, tag)) selected.removeAll { it.equals(tag, ignoreCase = true) } else selected.add(tag)
    }

    FullScreenSheet(
        title = if (request.addOnly) (if (count == 1) L("Tag per 1 sessione", "Tags for 1 session") else L("Tag per $count sessioni", "Tags for $count sessions"))
        else L("Tag della sessione", "Session tags"),
        onCancel = onDismiss,
        confirmLabel = L("Fine", "Done"),
        onConfirm = {
            // Un tag scritto ma non ancora aggiunto vale lo stesso.
            addNewTag()
            // I colori dei tag nuovi si salvano solo se il tag resta su qualche sessione.
            createdColors.forEach { (tag, color) -> if (Tags.contains(selected, tag)) store.setColor(color, tag) }
            if (request.addOnly) store.addTags(selected.toList(), request.sessionIds)
            else request.sessionIds.firstOrNull()?.let { store.setTags(selected.toList(), it) }
            onDismiss()
        }
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                newTag, { newTag = it.take(Tags.MAX_LENGTH) },
                placeholder = { Text(L("Nuovo tag, es. mattina", "New tag, e.g. morning")) },
                singleLine = true, colors = fieldColors(), modifier = Modifier.weight(1f),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { addNewTag() })
            )
            IconButton(onClick = { addNewTag() }, enabled = cleanNew.isNotEmpty()) {
                Icon(Icons.Filled.AddCircle, L("Aggiungi il tag", "Add tag"), tint = if (cleanNew.isNotEmpty()) AppColors.Mint else Color.White.copy(alpha = 0.3f))
            }
        }
        TagColorPicker(newColor, size = 26.dp) { newColor = it }
        SectionFooter(
            if (request.addOnly) L("I tag scelti si aggiungono a quelli che le sessioni hanno già. Tocca la tavolozza per cambiare nome e colore a un tag.",
                "The chosen tags are added to the ones the sessions already have. Tap the palette to change a tag's name and color.")
            else L("Tocca un tag per metterlo o toglierlo. Tocca la tavolozza per cambiarne nome e colore o eliminarlo.",
                "Tap a tag to add or remove it. Tap the palette to change its name and color, or delete it.")
        )

        if (options.isNotEmpty()) {
            SectionHeader(L("Tag", "Tags"))
            CardGroup {
                options.forEach { tag ->
                    val on = Tags.contains(selected, tag)
                    val saved = Tags.contains(store.allTags, tag)
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(value = on, onValueChange = { toggle(tag) })
                            .padding(start = 16.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(Modifier.size(14.dp).clip(CircleShape).background(colorOf(tag).color))
                        Spacer(Modifier.width(12.dp))
                        Text(tag, color = Color.White, fontSize = 16.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (on) Icon(Icons.Filled.Check, null, tint = AppColors.Mint)
                        // Un tag appena scritto non è ancora salvato in nessuna sessione: non c'è niente da modificare.
                        if (saved) {
                            IconButton(onClick = { editing = tag }) {
                                Icon(Icons.Filled.Palette, L("Modifica $tag", "Edit $tag"), tint = Color.White.copy(alpha = 0.5f))
                            }
                        } else {
                            Spacer(Modifier.width(48.dp))
                        }
                    }
                }
            }
        }
    }

    editing?.let { tag ->
        TagSettingsSheet(store, tag, onDismiss = { editing = null }) { newName ->
            // Il tag rinominato o eliminato si aggiorna anche nella scelta in corso.
            val wasSelected = Tags.contains(selected, tag)
            selected.removeAll { it.equals(tag, ignoreCase = true) }
            created.removeAll { it.equals(tag, ignoreCase = true) }
            if (newName != null && wasSelected && !Tags.contains(selected, newName)) selected.add(newName)
        }
    }
}

// MARK: - Note

/** Scheda "Nota" del dettaglio sessione. */
@Composable
fun NoteCard(store: HistoryStore, sessionId: String, note: String) {
    var editing by remember { mutableStateOf(false) }
    DetailCard(L("Nota", "Note"), trailing = {
        TextButton(onClick = { editing = true }) {
            Text(if (note.isEmpty()) L("Aggiungi", "Add") else L("Modifica", "Edit"), color = AppColors.Mint, fontWeight = FontWeight.SemiBold)
        }
    }) {
        if (note.isEmpty()) {
            Text(L("Nessuna nota. Scrivi com'è andata, come ti sentivi o cosa vuoi ricordare.",
                "No note. Write how it went, how you felt or anything you want to remember."), color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp)
        } else {
            Text(note, color = Color.White, fontSize = 15.sp)
        }
    }
    if (editing) {
        var text by remember { mutableStateOf(note) }
        val max = 1000
        FullScreenSheet(
            title = L("Nota", "Note"),
            onCancel = { editing = false },
            confirmLabel = L("Salva", "Save"),
            onConfirm = { store.setNote(text, sessionId); editing = false }
        ) {
            val focus = remember { FocusRequester() }
            LaunchedEffect(Unit) { focus.requestFocus() }
            OutlinedTextField(text, { text = it.take(max) }, colors = fieldColors(), modifier = Modifier.fillMaxWidth().heightIn(min = 220.dp).focusRequester(focus))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (text.isNotEmpty()) {
                    TextButton(onClick = { text = "" }) { Text(L("Cancella testo", "Clear text"), color = AppColors.Stop, fontWeight = FontWeight.SemiBold) }
                }
                Spacer(Modifier.weight(1f))
                Text("${text.length}/$max", color = Color.White.copy(alpha = 0.5f), fontSize = 12.sp, style = tabular, textAlign = TextAlign.End)
            }
        }
    }
}
