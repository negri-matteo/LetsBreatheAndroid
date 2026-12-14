package io.github.negrimatteo.letsbreathe

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.outlined.MobileOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun ApneaScreen(vm: AppViewModel) {
    val engine = vm.apnea
    val state = engine.state

    val accent = when (state) {
        ApneaEngine.State.IDLE -> AppColors.Mint
        ApneaEngine.State.HOLDING -> if (engine.beatTarget) AppColors.Mint else AppColors.Cyan
        ApneaEngine.State.RESTING -> AppColors.Cobalt
    }
    val orbScale = when (state) {
        ApneaEngine.State.IDLE -> 0.84f
        ApneaEngine.State.HOLDING -> 1f // polmoni pieni
        ApneaEngine.State.RESTING -> 0.8f
    }
    val target = engine.target
    val ringProgress = if (state == ApneaEngine.State.HOLDING && target != null && target > 0) minOf((engine.elapsed / target).toFloat(), 1f) else 0f
    val caption = when (state) {
        ApneaEngine.State.IDLE -> L("tocca per partire", "tap to start")
        ApneaEngine.State.HOLDING -> L("tocca per fermare", "tap to stop")
        ApneaEngine.State.RESTING -> L("recupero ${engine.restSeconds.clockString()}", "recovery ${engine.restSeconds.clockString()}")
    }
    val (title, hint, next) = when (state) {
        ApneaEngine.State.IDLE -> Triple(
            L("Pronto?", "Ready?"),
            L("Tocca il cerchio per far partire il cronometro", "Tap the circle to start the stopwatch"),
            L("Allenati seduto o sdraiato, mai in acqua e mai da solo", "Train seated or lying down, never in water and never alone")
        )
        ApneaEngine.State.HOLDING -> Triple(
            L("Trattieni", "Hold"),
            when {
                target == null -> L("Primo tentativo della sessione", "First attempt of the session")
                engine.beatTarget -> L("Hai superato il tentativo precedente", "You beat your previous attempt")
                else -> L("Da superare: ${target.stopwatchString()}", "To beat: ${target.stopwatchString()}")
            },
            L("Tocca il cerchio per fermare", "Tap the circle to stop")
        )
        ApneaEngine.State.RESTING -> Triple(
            L("Recupera", "Recover"),
            if (engine.attempts.lastOrNull()?.beatPrevious == true) L("Tentativo migliore del precedente", "Better than your previous attempt")
            else L("Respira con calma prima di ripartire", "Breathe calmly before going again"),
            L("Tocca il cerchio per ripartire da zero", "Tap the circle to start again from zero")
        )
    }
    val titleColor by animateColorAsState(accent, label = "apneaTitle")

    val view = LocalView.current
    val awake = state != ApneaEngine.State.IDLE
    DisposableEffect(awake) {
        view.keepScreenOn = awake
        onDispose { view.keepScreenOn = false }
    }

    Box(Modifier.fillMaxSize()) {
        AppBackground(accent)
        Column(
            Modifier.fillMaxSize().padding(horizontal = 16.dp).padding(top = 8.dp, bottom = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Apnea", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    Text(L("Cronometro del respiro trattenuto", "Breath-hold stopwatch"), color = Color.White.copy(alpha = 0.65f), fontSize = 15.sp)
                }
                GlassIconButton(
                    if (engine.soundEnabled) AppIcons.soundOn else AppIcons.soundOff,
                    if (engine.soundEnabled) L("Disattiva il segnale acustico", "Turn the beep off") else L("Attiva il segnale acustico", "Turn the beep on"),
                    tint = if (engine.soundEnabled) AppColors.Mint else Color.White.copy(alpha = 0.6f)
                ) {
                    engine.toggleSound()
                    vm.toast = Toast(if (engine.soundEnabled) AppIcons.soundOn else AppIcons.soundOff,
                        if (engine.soundEnabled) L("Segnale acustico attivato", "Beep on") else L("Segnale acustico disattivato", "Beep off"))
                }
                Spacer(Modifier.width(10.dp))
                GlassIconButton(
                    if (engine.hapticsEnabled) Icons.Filled.Vibration else Icons.Outlined.MobileOff,
                    if (engine.hapticsEnabled) L("Disattiva la vibrazione", "Turn vibration off") else L("Attiva la vibrazione", "Turn vibration on"),
                    tint = if (engine.hapticsEnabled) AppColors.Mint else Color.White.copy(alpha = 0.6f)
                ) {
                    engine.toggleHaptics()
                    vm.toast = Toast(if (engine.hapticsEnabled) Icons.Filled.Vibration else Icons.Outlined.MobileOff,
                        if (engine.hapticsEnabled) L("Vibrazione attivata", "Vibration on") else L("Vibrazione disattivata", "Vibration off"))
                }
            }

            StatRow {
                StatTile(L("Precedente", "Previous"), target?.stopwatchString() ?: "-", Modifier.weight(1f))
                StatTile(L("Migliore oggi", "Best today"), engine.best?.stopwatchString() ?: "-", Modifier.weight(1f), tint = AppColors.Cyan)
                StatTile("Record", vm.store.record?.stopwatchString() ?: "-", Modifier.weight(1f), tint = AppColors.Mint)
            }

            // I tentativi della sessione in corso, dal più recente.
            Box(Modifier.fillMaxWidth().height(32.dp), contentAlignment = Alignment.CenterStart) {
                if (engine.attempts.isEmpty()) {
                    Text(L("I tentativi della sessione compaiono qui", "This session's attempts appear here"), color = Color.White.copy(alpha = 0.5f), fontSize = 13.sp)
                } else {
                    val numbered = engine.attempts.mapIndexed { i, a -> i to a }.reversed()
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        items(numbered, key = { it.second.id }) { (index, attempt) ->
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    Modifier.clip(CircleShape).background(Color.White.copy(alpha = 0.08f)).padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("${index + 1}", color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                    Spacer(Modifier.width(6.dp))
                                    Text(attempt.duration.stopwatchString(), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, style = tabular)
                                    if (attempt.beatPrevious) {
                                        Spacer(Modifier.width(4.dp))
                                        Icon(Icons.Filled.ArrowUpward, L("superato il precedente", "beat the previous one"), tint = AppColors.Mint, modifier = Modifier.size(12.dp))
                                    }
                                }
                                // Recupero che ha preceduto il tentativo (l'elenco va dal più recente).
                                attempt.restBefore?.let { rest ->
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Filled.Pause, null, tint = AppColors.Cobalt, modifier = Modifier.size(12.dp))
                                        Text(rest.toInt().clockString(), color = AppColors.Cobalt, fontSize = 12.sp, style = tabular)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            BreathingOrb(
                color = accent,
                scale = orbScale,
                ringProgress = ringProgress,
                value = engine.elapsed.stopwatchString(),
                caption = caption,
                scaleDurationMs = 600,
                valueFontScale = 0.15f,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Button, onClick = engine::tap)
                    .semantics { contentDescription = "$title. ${engine.elapsed.stopwatchString()}. $next" }
            )

            Column(Modifier.fillMaxWidth().heightIn(min = 88.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(title, color = titleColor, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                Text(hint, color = Color.White.copy(alpha = 0.8f), fontSize = 16.sp, textAlign = TextAlign.Center)
                Text(next, color = Color.White.copy(alpha = 0.55f), fontSize = 13.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
            }

            val endAlpha by animateFloatAsState(if (state == ApneaEngine.State.IDLE) 0f else 1f, label = "end")
            Row(
                Modifier.fillMaxWidth().alpha(endAlpha).clip(CircleShape).background(Color.White.copy(alpha = 0.08f))
                    .border(1.dp, AppColors.Stroke, CircleShape)
                    .clickable(enabled = state != ApneaEngine.State.IDLE, role = Role.Button, onClick = vm::endApneaSession)
                    .padding(vertical = 14.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Filled.Stop, null, tint = AppColors.Stop)
                Spacer(Modifier.width(8.dp))
                Text(L("Termina e salva la sessione", "End and save the session"), color = AppColors.Stop, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
