package io.github.negrimatteo.letsbreathe

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import kotlinx.coroutines.delay

private data class EditorRequest(val profile: BreathingProfile, val editingIndex: Int?)

@Composable
fun BreathingScreen(vm: AppViewModel) {
    val engine = vm.breathing
    var showList by remember { mutableStateOf(false) }
    var editor by remember { mutableStateOf<EditorRequest?>(null) }
    var banner by remember { mutableStateOf<BreathingEngine.Completion?>(null) }

    val accent = when (engine.state) {
        BreathingEngine.State.IDLE -> AppColors.Mint
        BreathingEngine.State.COUNTDOWN -> AppColors.Azure
        else -> engine.currentAction.color
    }

    // Lo schermo resta acceso durante la sessione.
    val view = LocalView.current
    val awake = engine.keepsScreenAwake
    DisposableEffect(awake) {
        view.keepScreenOn = awake
        onDispose { view.keepScreenOn = false }
    }
    // Il ticker non gira in background: pausa esplicita invece di una sessione "congelata".
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        when (engine.state) {
            BreathingEngine.State.RUNNING -> engine.pause()
            BreathingEngine.State.COUNTDOWN -> vm.stopAndRecord()
            else -> {}
        }
    }
    LaunchedEffect(engine.completion?.id) {
        val c = engine.completion ?: return@LaunchedEffect
        banner = c
        delay(3500)
        banner = null
    }

    Box(Modifier.fillMaxSize()) {
        AppBackground(accent)
        when {
            showList -> ProfilesList(
                vm = vm,
                onSelect = { vm.selectProfile(it); showList = false },
                onAdd = { editor = EditorRequest(BreathingProfile.draft(), null) },
                onEdit = { vm.selectProfile(it); editor = EditorRequest(vm.profiles[it], it) },
                onClose = { showList = false }
            )
            vm.profiles.isEmpty() -> EmptyTimers(
                onAdd = { editor = EditorRequest(BreathingProfile.draft(), null) },
                onRestore = vm::restoreDefaults
            )
            else -> TimerScreen(vm, accent, onOpenList = { showList = true }, onEdit = {
                vm.selectedProfile?.let { editor = EditorRequest(it, vm.selectedIndex) }
            })
        }

        AnimatedVisibility(banner != null, enter = fadeIn() + slideInVertically { -it }, exit = fadeOut() + slideOutVertically { -it },
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 8.dp)) {
            banner?.let { CompletionBanner(it) }
        }
    }

    editor?.let { request ->
        ProfileEditor(
            initial = request.profile,
            isNew = request.editingIndex == null,
            onSave = { if (vm.commitProfile(it, request.editingIndex)) { editor = null; showList = false } },
            onCancel = { editor = null }
        )
    }
}

@Composable
private fun TimerScreen(vm: AppViewModel, accent: Color, onOpenList: () -> Unit, onEdit: () -> Unit) {
    val engine = vm.breathing
    val profile = vm.selectedProfile ?: return
    val state = engine.state

    fun smooth(x: Float) = x * x * (3 - 2 * x)
    val low = 0.74f
    val high = 1f
    val idle = low + (high - low) * 0.35f
    // Il cerchio segue il respiro: cresce in inspirazione, resta grande nella prima trattenuta,
    // si restringe in espirazione, resta piccolo nella seconda trattenuta.
    val orbScale = when (state) {
        BreathingEngine.State.IDLE -> idle
        BreathingEngine.State.COUNTDOWN -> idle + (low - idle) * smooth(engine.phaseProgress)
        else -> {
            val p = smooth(engine.phaseProgress)
            when (engine.currentAction) {
                BreathingAction.INHALE -> low + (high - low) * p
                BreathingAction.HOLD1 -> high
                BreathingAction.EXHALE -> high - (high - low) * p
                BreathingAction.HOLD2 -> low
            }
        }
    }
    val orbValue = when (state) {
        BreathingEngine.State.IDLE -> profile.totalSeconds.clockString()
        BreathingEngine.State.COUNTDOWN -> "${engine.countdownLeft}"
        else -> "${engine.secondsLeft}"
    }
    val orbCaption = when (state) {
        BreathingEngine.State.IDLE -> L("durata", "duration")
        BreathingEngine.State.COUNTDOWN -> L("inizio tra", "starts in")
        BreathingEngine.State.RUNNING -> L("secondi", "seconds")
        BreathingEngine.State.PAUSED -> L("in pausa", "paused")
    }
    val (title, hint, next) = when (state) {
        BreathingEngine.State.IDLE -> Triple(L("Pronto?", "Ready?"), L("Siediti comodo e premi play", "Sit comfortably and press play"), L("Respira seguendo il cerchio", "Breathe along with the circle"))
        BreathingEngine.State.COUNTDOWN -> Triple(L("Preparati", "Get ready"), L("Rilassa le spalle e respira normalmente", "Relax your shoulders and breathe normally"), "")
        BreathingEngine.State.RUNNING -> {
            val action = engine.currentAction
            val upcoming = engine.upcomingPhase
            val n = if (upcoming != null) L("Poi: ${upcoming.first.title}, ${upcoming.second}s", "Next: ${upcoming.first.title}, ${upcoming.second}s") else L("Ultima fase", "Last phase")
            Triple(action.shortTitle, action.hint, n)
        }
        BreathingEngine.State.PAUSED -> Triple(L("In pausa", "Paused"), L("Premi play per riprendere", "Press play to resume"), L("Ciclo ${engine.cycle} di ${profile.cycles}", "Cycle ${engine.cycle} of ${profile.cycles}"))
    }
    val progressCaption = when (state) {
        BreathingEngine.State.IDLE -> L("${profile.cycles} cicli, ${profile.totalSeconds.clockString()}", "${profile.cycles} cycles, ${profile.totalSeconds.clockString()}")
        BreathingEngine.State.COUNTDOWN -> L("Si parte tra ${engine.countdownLeft}", "Starting in ${engine.countdownLeft}")
        else -> {
            val remaining = kotlin.math.ceil(profile.totalSeconds * (1 - engine.sessionProgress)).toInt()
            L("Ciclo ${engine.cycle} di ${profile.cycles}, restano ${remaining.clockString()}", "Cycle ${engine.cycle} of ${profile.cycles}, ${remaining.clockString()} left")
        }
    }
    val titleColor by animateColorAsState(accent, label = "title")

    Column(
        Modifier.fillMaxSize().padding(horizontal = 16.dp).padding(top = 8.dp, bottom = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Intestazione: nome del timer (apre l'elenco) e pulsante di modifica.
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.size(44.dp))
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                    .clickable(enabled = !engine.isActive, onClickLabel = L("Apri l'elenco dei timer", "Open the timer list"), onClick = onOpenList)
                    .padding(4.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(profile.name, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Icon(Icons.Filled.KeyboardArrowDown, null, tint = AppColors.Mint)
                }
                Spacer(Modifier.height(4.dp))
                PatternChips(profile)
            }
            GlassIconButton(Icons.Filled.Tune, L("Modifica timer", "Edit timer"), enabled = !engine.isActive, onClick = onEdit)
        }

        // Cambio rapido tra timer a un tocco, visibile solo quando la sessione non è attiva.
        val chipsAlpha by animateFloatAsState(if (engine.isActive) 0f else 1f, label = "chips")
        Box(Modifier.fillMaxWidth().height(38.dp).alpha(chipsAlpha)) {
            if (chipsAlpha > 0f) ProfileChips(vm, enabled = !engine.isActive)
        }

        // Avanzamento della sessione
        Column(Modifier.fillMaxWidth().semantics {
            contentDescription = L("Progresso della sessione ${(engine.sessionProgress * 100).toInt()} per cento", "Session progress ${(engine.sessionProgress * 100).toInt()} percent")
        }, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (profile.cycles <= 10) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        repeat(profile.cycles) { index ->
                            val current = state != BreathingEngine.State.IDLE && index == engine.cycle - 1
                            val color = when {
                                state == BreathingEngine.State.IDLE -> Color.White.copy(alpha = 0.18f)
                                index < engine.cycle - 1 -> AppColors.Mint
                                current -> accent
                                else -> Color.White.copy(alpha = 0.18f)
                            }
                            val w by animateDpAsState(if (current) 22.dp else 8.dp, label = "dot")
                            Box(Modifier.width(w).height(8.dp).clip(CircleShape).background(color))
                        }
                    }
                }
                Spacer(Modifier.weight(1f))
                Text(progressCaption, color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, style = tabular)
            }
            Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.10f))) {
                Box(Modifier.fillMaxWidth(engine.sessionProgress).fillMaxHeight().clip(CircleShape).background(AppColors.AccentGradient))
            }
        }

        BreathingOrb(
            color = accent,
            scale = orbScale,
            ringProgress = if (state == BreathingEngine.State.IDLE) 0f else engine.phaseProgress,
            value = orbValue,
            caption = orbCaption,
            dimmed = state == BreathingEngine.State.PAUSED,
            modifier = Modifier.fillMaxWidth().weight(1f).semantics { contentDescription = "$title. $orbValue $orbCaption" }
        )

        Column(Modifier.fillMaxWidth().heightIn(min = 96.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, color = titleColor, fontSize = 32.sp, fontWeight = FontWeight.Bold)
            Text(hint, color = Color.White.copy(alpha = 0.8f), fontSize = 16.sp, textAlign = TextAlign.Center)
            Text(next, color = Color.White.copy(alpha = 0.55f), fontSize = 13.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
        }

        // Comandi: stop, play/pausa, suono
        Row(horizontalArrangement = Arrangement.spacedBy(36.dp), verticalAlignment = Alignment.CenterVertically) {
            GlassIconButton(Icons.Filled.Stop, L("Ferma la sessione", "Stop the session"), size = 56.dp, tint = AppColors.Stop,
                enabled = engine.isActive, onClick = vm::stopAndRecord)
            val countdown = state == BreathingEngine.State.COUNTDOWN
            val primaryLabel = when (state) {
                BreathingEngine.State.RUNNING -> L("Pausa", "Pause")
                BreathingEngine.State.PAUSED -> L("Riprendi", "Resume")
                else -> L("Avvia", "Start")
            }
            Box(
                Modifier.size(84.dp).alpha(if (countdown) 0.5f else 1f).clip(CircleShape).background(AppColors.AccentGradient)
                    .border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape)
                    .clickable(enabled = !countdown, onClickLabel = primaryLabel, onClick = vm::primaryAction)
                    .semantics { contentDescription = primaryLabel },
                contentAlignment = Alignment.Center
            ) {
                Icon(if (state == BreathingEngine.State.RUNNING) Icons.Filled.Pause else Icons.Filled.PlayArrow, null,
                    tint = AppColors.Ink, modifier = Modifier.size(40.dp))
            }
            GlassIconButton(
                if (profile.soundEnabled) AppIcons.soundOn else AppIcons.soundOff,
                if (profile.soundEnabled) L("Disattiva il suono", "Turn sound off") else L("Attiva il suono", "Turn sound on"),
                size = 56.dp,
                tint = if (profile.soundEnabled) AppColors.Mint else Color.White.copy(alpha = 0.6f),
                onClick = vm::toggleSound
            )
        }
    }
}

/** Fino a 5 timer stanno tutti in una riga, a larghezza uguale. Con più timer la riga scorre. */
@Composable
private fun ProfileChips(vm: AppViewModel, enabled: Boolean) {
    val fill = vm.profiles.size <= 5
    val rowModifier = if (fill) Modifier.fillMaxWidth() else Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
    Row(rowModifier, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        vm.profiles.forEachIndexed { index, profile ->
            val selected = index == vm.selectedIndex
            Box(
                (if (fill) Modifier.weight(1f) else Modifier)
                    .height(38.dp)
                    .clip(CircleShape)
                    .background(if (selected) AppColors.AccentGradient else Brush.linearGradient(listOf(Color.White.copy(alpha = 0.08f), Color.White.copy(alpha = 0.08f))))
                    .border(if (selected) 0.dp else 1.dp, AppColors.Stroke, CircleShape)
                    .clickable(enabled = enabled) { vm.selectProfile(index) }
                    .padding(horizontal = if (fill) 6.dp else 14.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(profile.name, color = if (selected) AppColors.Ink else Color.White.copy(alpha = 0.85f), fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun CompletionBanner(summary: BreathingEngine.Completion) {
    Row(
        Modifier.clip(RoundedCornerShape(18.dp)).background(Color(0xE6102233))
            .border(1.dp, AppColors.Mint.copy(alpha = 0.4f), RoundedCornerShape(18.dp))
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Filled.Verified, null, tint = AppColors.Mint, modifier = Modifier.size(28.dp))
        Spacer(Modifier.width(12.dp))
        Column {
            Text(L("Sessione completata", "Session complete"), color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
            Text(L("${summary.name}, ${summary.cycles} cicli, ${summary.seconds.clockString()}", "${summary.name}, ${summary.cycles} cycles, ${summary.seconds.clockString()}"),
                color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp)
        }
    }
}

@Composable
private fun EmptyTimers(onAdd: () -> Unit, onRestore: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Icon(AppIcons.breathe, null, tint = AppColors.Mint, modifier = Modifier.size(54.dp))
        Spacer(Modifier.height(16.dp))
        Text(L("Nessun timer", "No timers"), color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        CenteredText(L("Crea la tua prima routine di respirazione oppure riparti dai timer di esempio.", "Create your first breathing routine, or start again from the sample timers."))
        Spacer(Modifier.height(16.dp))
        AccentButton(L("Nuovo timer", "New timer"), icon = Icons.Filled.Add, onClick = onAdd)
        TextButton(onClick = onRestore) { Text(L("Ripristina i timer di esempio", "Restore sample timers"), color = AppColors.Mint, fontWeight = FontWeight.SemiBold) }
    }
}

// MARK: - Elenco timer

@Composable
private fun ProfilesList(vm: AppViewModel, onSelect: (Int) -> Unit, onAdd: () -> Unit, onEdit: (Int) -> Unit, onClose: () -> Unit) {
    var pendingDelete by remember { mutableStateOf<Int?>(null) }
    BackHandler(onBack = onClose)
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(L("I miei timer", "My timers"), color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.Bold)
                Text(if (vm.profiles.size == 1) "1 routine" else L("${vm.profiles.size} routine", "${vm.profiles.size} routines"),
                    color = Color.White.copy(alpha = 0.65f), fontSize = 15.sp)
            }
            GlassIconButton(Icons.Filled.Add, L("Nuovo timer", "New timer"), size = 48.dp, tint = AppColors.Mint, onClick = onAdd)
            Spacer(Modifier.width(10.dp))
            GlassIconButton(Icons.Filled.Close, L("Chiudi l'elenco", "Close list"), size = 48.dp, onClick = onClose)
        }
        LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp)) {
            if (vm.profiles.isEmpty()) {
                item { CenteredText(L("Non hai ancora nessun timer. Tocca + per crearne uno.", "You don't have any timers yet. Tap + to create one."), Modifier.fillMaxWidth().padding(top = 40.dp)) }
            }
            itemsIndexed(vm.profiles, key = { _, p -> p.id }) { index, profile ->
                ProfileCard(
                    profile, selected = index == vm.selectedIndex,
                    onSelect = { onSelect(index) }, onEdit = { onEdit(index) },
                    onDuplicate = { vm.duplicateProfile(index) }, onDelete = { pendingDelete = index }
                )
            }
        }
    }
    pendingDelete?.let { index ->
        ConfirmDialog(
            title = L("Eliminare questo timer?", "Delete this timer?"),
            message = L("«${vm.profiles.getOrNull(index)?.name}» verrà rimosso e l'azione non si può annullare.", "“${vm.profiles.getOrNull(index)?.name}” will be removed. This can't be undone."),
            confirmLabel = L("Elimina", "Delete"),
            onConfirm = { vm.deleteProfile(index) },
            onDismiss = { pendingDelete = null }
        )
    }
}

@Composable
private fun ProfileCard(profile: BreathingProfile, selected: Boolean, onSelect: () -> Unit, onEdit: () -> Unit, onDuplicate: () -> Unit, onDelete: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(20.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape)
            .background(if (selected) AppColors.Mint.copy(alpha = 0.10f) else AppColors.Card)
            .border(if (selected) 1.5.dp else 1.dp, if (selected) AppColors.Mint.copy(alpha = 0.7f) else AppColors.Stroke, shape)
            .clickable(onClick = onSelect)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(48.dp).clip(CircleShape).background(AppColors.AccentGradient), contentAlignment = Alignment.Center) {
            Text(profile.name.take(1).uppercase(), color = AppColors.Ink, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(profile.name, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false))
                if (selected) {
                    Spacer(Modifier.width(8.dp))
                    Text(L("In uso", "In use"), color = AppColors.Ink, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.clip(CircleShape).background(AppColors.Mint).padding(horizontal = 8.dp, vertical = 2.dp))
                }
            }
            Text(L("${profile.cycles} cicli, ${profile.totalSeconds.clockString()} in totale", "${profile.cycles} cycles, ${profile.totalSeconds.clockString()} total"),
                color = Color.White.copy(alpha = 0.65f), fontSize = 13.sp)
            PatternChips(profile)
        }
        Box {
            IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, L("Azioni", "Actions"), tint = Color.White.copy(alpha = 0.8f)) }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text(L("Usa questo timer", "Use this timer")) }, leadingIcon = { Icon(Icons.Filled.PlayArrow, null) }, onClick = { menu = false; onSelect() })
                DropdownMenuItem(text = { Text(L("Modifica", "Edit")) }, leadingIcon = { Icon(Icons.Filled.Edit, null) }, onClick = { menu = false; onEdit() })
                DropdownMenuItem(text = { Text(L("Duplica", "Duplicate")) }, leadingIcon = { Icon(Icons.Filled.ContentCopy, null) }, onClick = { menu = false; onDuplicate() })
                HorizontalDivider()
                DropdownMenuItem(text = { Text(L("Elimina", "Delete"), color = AppColors.Stop) }, leadingIcon = { Icon(Icons.Filled.Delete, null, tint = AppColors.Stop) }, onClick = { menu = false; onDelete() })
            }
        }
    }
}

// MARK: - Editor (nuovo timer e modifica)

@Composable
private fun ProfileEditor(initial: BreathingProfile, isNew: Boolean, onSave: (BreathingProfile) -> Unit, onCancel: () -> Unit) {
    var profile by remember { mutableStateOf(initial) }
    var showAdvanced by remember { mutableStateOf(false) }
    val valid = profile.name.isNotBlank() && profile.cycleSeconds > 0

    FullScreenSheet(
        title = if (isNew) L("Nuovo timer", "New timer") else L("Modifica timer", "Edit timer"),
        onCancel = onCancel,
        confirmLabel = L("Salva", "Save"),
        confirmEnabled = valid,
        onConfirm = { onSave(profile) }
    ) {
        SectionHeader(L("Nome", "Name"))
        OutlinedTextField(
            value = profile.name,
            onValueChange = { profile = profile.copy(name = it.take(40)) },
            placeholder = { Text(L("Es. Respiro del mattino", "E.g. Morning breath")) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
            colors = fieldColors(),
            modifier = Modifier.fillMaxWidth()
        )

        SectionHeader(L("Modelli rapidi", "Quick presets"))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BreathingPreset.all.forEach { preset ->
                Column(
                    Modifier.clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = 0.08f))
                        .clickable {
                            val current = profile.name.trim()
                            profile = profile.copy(
                                inhale = preset.inhale, hold1 = preset.hold1, exhale = preset.exhale, hold2 = preset.hold2,
                                name = if (current.isEmpty() || current in listOf("Personalizzato", "Custom")) preset.name else profile.name
                            )
                        }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text(preset.name, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text(preset.pattern, color = AppColors.Mint, fontSize = 12.sp, style = tabular)
                    Text(preset.note, color = Color.White.copy(alpha = 0.6f), fontSize = 11.sp)
                }
            }
        }

        SectionHeader(L("Fasi del ciclo", "Cycle phases"))
        CardGroup {
            BreathingAction.entries.forEachIndexed { index, action ->
                val seconds = profile.durations[index]
                Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(34.dp).clip(CircleShape).background(action.color.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                        Box(Modifier.size(12.dp).clip(CircleShape).background(action.color))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(action.title, color = Color.White, fontSize = 16.sp)
                        Text(action.hint, color = Color.White.copy(alpha = 0.55f), fontSize = 12.sp)
                    }
                    Text(if (seconds == 0) L("Salta", "Skip") else "${seconds}s", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                        style = tabular, textAlign = TextAlign.End, modifier = Modifier.width(52.dp))
                    Stepper(seconds, 0..60, label = action.title) { profile = profile.withDuration(action, it) }
                }
            }
            HorizontalDivider(color = AppColors.Stroke)
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(L("Cicli", "Cycles"), color = Color.White, fontSize = 16.sp, modifier = Modifier.weight(1f))
                Text("${profile.cycles}", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, style = tabular)
                Stepper(profile.cycles, 1..30, label = L("cicli", "cycles")) { profile = profile.copy(cycles = it) }
            }
        }
        SectionFooter(L("Imposta 0 secondi per saltare una fase.", "Set 0 seconds to skip a phase."))

        SectionHeader(L("Anteprima", "Preview"))
        CardGroup {
            // Barra proporzionale: si vede subito com'è fatto il ciclo.
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp).height(24.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                BreathingAction.entries.forEachIndexed { index, action ->
                    val seconds = profile.durations[index]
                    if (seconds > 0) Box(Modifier.weight(seconds.toFloat()).fillMaxHeight().clip(RoundedCornerShape(6.dp)).background(action.color))
                }
            }
            ListRow(L("Un ciclo", "One cycle"), trailing = { Text(profile.cycleSeconds.clockString(), color = Color.White, style = tabular) })
            ListRow(L("Sessione completa", "Full session"), trailing = { Text(profile.totalSeconds.clockString(), color = AppColors.Mint, style = tabular) })
        }

        SectionHeader(L("Suono e vibrazione", "Sound and vibration"))
        CardGroup {
            SwitchRow(L("Suono", "Sound"), profile.soundEnabled) { profile = profile.copy(soundEnabled = it) }
            SwitchRow(L("Beep a ogni secondo", "Beep every second"), profile.tickEnabled, enabled = profile.soundEnabled) { profile = profile.copy(tickEnabled = it) }
            SwitchRow(L("Vibrazione al cambio fase", "Vibrate on phase change"), profile.hapticsEnabled) { profile = profile.copy(hapticsEnabled = it) }
            ListRow(L("Toni avanzati", "Advanced tones"), onClick = { showAdvanced = !showAdvanced }, trailing = {
                Icon(Icons.Filled.KeyboardArrowDown, null, tint = AppColors.Mint)
            })
            if (showAdvanced) {
                ToneRow("Beep", profile.beepSound, bell = false) { profile = profile.copy(beepSound = it) }
                ToneRow(L("Cambio fase", "Phase change"), profile.tinSound, bell = true) { profile = profile.copy(tinSound = it) }
            }
        }
    }
}

@Composable
private fun ToneRow(title: String, value: Int, bell: Boolean, onChange: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("$title: $value Hz", color = Color.White, fontSize = 15.sp, style = tabular, modifier = Modifier.weight(1f))
        TextButton(onClick = { ToneGenerator.play(value, if (bell) 0.6 else 0.15, bell) }) { Text(L("Prova", "Test"), color = AppColors.Mint) }
        Stepper(value, 200..2000, step = 10, label = title, onChange = onChange)
    }
}

@Composable
fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = AppColors.Mint,
    unfocusedBorderColor = AppColors.Stroke,
    focusedContainerColor = AppColors.Card,
    unfocusedContainerColor = AppColors.Card,
    cursorColor = AppColors.Mint,
    focusedTextColor = Color.White,
    unfocusedTextColor = Color.White,
)
