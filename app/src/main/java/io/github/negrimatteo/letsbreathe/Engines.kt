package io.github.negrimatteo.letsbreathe

import android.app.Application
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlin.math.ceil
import kotlin.math.min

// MARK: - Fasi e timer

enum class BreathingAction(val color: Color) {
    INHALE(AppColors.Mint), HOLD1(AppColors.Cyan), EXHALE(AppColors.Azure), HOLD2(AppColors.Cobalt);

    val title: String
        get() = when (this) {
            INHALE -> L("Inspira", "Inhale")
            HOLD1 -> L("Trattieni 1", "Hold 1")
            EXHALE -> L("Espira", "Exhale")
            HOLD2 -> L("Trattieni 2", "Hold 2")
        }

    val shortTitle: String
        get() = when (this) {
            INHALE -> L("Inspira", "Inhale")
            HOLD1, HOLD2 -> L("Trattieni", "Hold")
            EXHALE -> L("Espira", "Exhale")
        }

    /** Suggerimento mostrato sotto il titolo della fase: distingue anche le due trattenute. */
    val hint: String
        get() = when (this) {
            INHALE -> L("Dal naso, lentamente", "Slowly, through your nose")
            HOLD1 -> L("A polmoni pieni", "With full lungs")
            EXHALE -> L("Svuota con calma", "Empty your lungs gently")
            HOLD2 -> L("A polmoni vuoti", "With empty lungs")
        }
}

@Serializable
data class BreathingProfile(
    val id: String = newId(),
    val name: String,
    val inhale: Int,
    val hold1: Int,
    val exhale: Int,
    val hold2: Int,
    val cycles: Int,
    val soundEnabled: Boolean = true,
    val beepSound: Int = 440,
    val tinSound: Int = 880,
    val hapticsEnabled: Boolean = true,
    val tickEnabled: Boolean = true,
) {
    val durations: List<Int> get() = listOf(inhale, hold1, exhale, hold2)
    val cycleSeconds: Int get() = inhale + hold1 + exhale + hold2
    val totalSeconds: Int get() = cycleSeconds * cycles

    /** Testo per TalkBack, ad esempio "Inspira 4 secondi, Trattieni 1 4 secondi". */
    val spokenPattern: String
        get() = BreathingAction.entries.withIndex().filter { durations[it.index] > 0 }
            .joinToString(", ") { L("${it.value.title} ${durations[it.index]} secondi", "${it.value.title} ${durations[it.index]} seconds") }

    fun withDuration(action: BreathingAction, seconds: Int) = when (action) {
        BreathingAction.INHALE -> copy(inhale = seconds)
        BreathingAction.HOLD1 -> copy(hold1 = seconds)
        BreathingAction.EXHALE -> copy(exhale = seconds)
        BreathingAction.HOLD2 -> copy(hold2 = seconds)
    }

    companion object {
        fun draft() = BreathingProfile(name = L("Personalizzato", "Custom"), inhale = 4, hold1 = 2, exhale = 4, hold2 = 2,
            cycles = 3, beepSound = 420, tinSound = 840)

        fun defaults() = listOf(
            BreathingProfile(name = "Calm", inhale = 4, hold1 = 4, exhale = 4, hold2 = 4, cycles = 3, beepSound = 440, tinSound = 880),
            BreathingProfile(name = "Focus", inhale = 5, hold1 = 2, exhale = 5, hold2 = 2, cycles = 4, beepSound = 550, tinSound = 990),
            BreathingProfile(name = "Relax", inhale = 3, hold1 = 3, exhale = 6, hold2 = 3, cycles = 5, beepSound = 660, tinSound = 1100),
            BreathingProfile(name = "Energy", inhale = 6, hold1 = 2, exhale = 2, hold2 = 2, cycles = 3, beepSound = 770, tinSound = 1200),
            BreathingProfile(name = "Sleep", inhale = 4, hold1 = 7, exhale = 8, hold2 = 0, cycles = 4, beepSound = 660, tinSound = 880),
        )
    }
}

data class BreathingPreset(val name: String, val note: String, val inhale: Int, val hold1: Int, val exhale: Int, val hold2: Int) {
    val pattern: String get() = "$inhale-$hold1-$exhale-$hold2"

    companion object {
        // Calcolato a ogni accesso: i testi seguono la lingua scelta.
        val all: List<BreathingPreset>
            get() = listOf(
                BreathingPreset("Box", L("Calma e focus", "Calm and focus"), 4, 4, 4, 4),
                BreathingPreset("4-7-8", L("Prima di dormire", "Before sleep"), 4, 7, 8, 0),
                BreathingPreset(L("Coerente", "Coherent"), L("Equilibrio", "Balance"), 5, 0, 5, 0),
                BreathingPreset(L("Diaframmatico", "Diaphragmatic"), L("Anti-stress", "Stress relief"), 4, 0, 6, 0),
                BreathingPreset(L("Triangolo", "Triangle"), L("Concentrazione", "Concentration"), 4, 4, 4, 0),
            )
    }
}

// MARK: - Motore della sessione di respirazione
//
// Un unico ticker da 50 ms calcola il progresso dal tempo reale trascorso:
// niente deriva, pausa che congela davvero l'animazione, anello e cerchio sempre in sincrono.

class BreathingEngine(private val scope: CoroutineScope) {
    enum class State { IDLE, COUNTDOWN, RUNNING, PAUSED }

    data class Completion(val name: String, val cycles: Int, val seconds: Int, val id: Long = System.nanoTime())

    /** Dati di una sessione finita, completata o interrotta, da salvare nello storico. */
    data class Run(val profile: BreathingProfile, val start: Long, val end: Long, val seconds: Double, val completedCycles: Int, val completed: Boolean)

    companion object { const val COUNTDOWN_SECONDS = 3 }

    var state by mutableStateOf(State.IDLE); private set
    var phaseIndex by mutableStateOf(0); private set
    var cycle by mutableStateOf(1); private set
    /** 0...1 nella fase corrente (o nel conto alla rovescia). */
    var phaseProgress by mutableStateOf(0f); private set
    var secondsLeft by mutableStateOf(0); private set
    var countdownLeft by mutableStateOf(COUNTDOWN_SECONDS); private set
    /** 0...1 sull'intera sessione. */
    var sessionProgress by mutableStateOf(0f); private set
    var completion by mutableStateOf<Completion?>(null)

    /** Chiamata quando una sessione arriva in fondo da sola. */
    var onFinished: (Run) -> Unit = {}

    private var profile: BreathingProfile? = null
    private var startedAt = 0L
    private var phaseElapsed = 0.0
    private var finishedSeconds = 0.0
    private var countdownElapsed = 0.0
    private var lastTick = 0L
    private var ticker: Job? = null
    private val sequence = BreathingAction.entries

    val isActive get() = state != State.IDLE
    val keepsScreenAwake get() = state == State.RUNNING || state == State.COUNTDOWN
    val currentAction get() = sequence[phaseIndex]

    val upcomingPhase: Pair<BreathingAction, Int>?
        get() {
            val p = profile ?: return null
            val next = nextPhase(phaseIndex, cycle) ?: return null
            return sequence[next.first] to p.durations[next.first]
        }

    fun start(profile: BreathingProfile) {
        stopTicker()
        ToneGenerator.stop()
        this.profile = profile
        completion = null
        startedAt = System.currentTimeMillis()
        resetValues()
        secondsLeft = profile.inhale
        state = State.COUNTDOWN
        playCountdownBeep()
        startTicker()
    }

    fun pause() {
        if (state != State.RUNNING) return
        stopTicker()
        ToneGenerator.stop()
        state = State.PAUSED
    }

    fun resume() {
        if (state != State.PAUSED) return
        state = State.RUNNING
        startTicker()
    }

    /** Ferma la sessione. Se era in corso restituisce i dati di quanto fatto fin qui. */
    fun stop(): Run? {
        val p = profile
        val run = if (p != null && state != State.IDLE) {
            val countdown = state == State.COUNTDOWN
            Run(p, startedAt, System.currentTimeMillis(), if (countdown) 0.0 else finishedSeconds + phaseElapsed,
                if (countdown) 0 else cycle - 1, false)
        } else null
        stopTicker()
        ToneGenerator.stop()
        resetValues()
        state = State.IDLE
        return run
    }

    /** Permette di spegnere/accendere il suono anche a sessione in corso. */
    fun setSound(enabled: Boolean) {
        profile = profile?.copy(soundEnabled = enabled)
        if (!enabled) ToneGenerator.stop()
    }

    private fun startTicker() {
        stopTicker()
        lastTick = SystemClock.elapsedRealtime()
        ticker = scope.launch {
            while (isActive) {
                delay(50)
                tick()
            }
        }
    }

    private fun stopTicker() {
        ticker?.cancel()
        ticker = null
    }

    private fun tick() {
        val now = SystemClock.elapsedRealtime()
        val dt = min((now - lastTick) / 1000.0, 0.25)
        lastTick = now
        when (state) {
            State.COUNTDOWN -> tickCountdown(dt)
            State.RUNNING -> tickRunning(dt)
            else -> {}
        }
    }

    private fun tickCountdown(dt: Double) {
        countdownElapsed += dt
        if (countdownElapsed >= COUNTDOWN_SECONDS) {
            val first = nextPhase(-1, 1)
            if (first == null) { stop(); return }
            state = State.RUNNING
            startPhase(first.first, first.second)
            return
        }
        phaseProgress = (countdownElapsed / COUNTDOWN_SECONDS).toFloat()
        val left = COUNTDOWN_SECONDS - countdownElapsed.toInt()
        if (left != countdownLeft) {
            countdownLeft = left
            playCountdownBeep()
        }
    }

    private fun startPhase(index: Int, cycle: Int) {
        val p = profile ?: return
        phaseIndex = index
        this.cycle = cycle
        phaseElapsed = 0.0
        phaseProgress = 0f
        secondsLeft = p.durations[index]
        if (p.hapticsEnabled) Haptics.phaseChange()
        if (p.soundEnabled) ToneGenerator.play(p.tinSound, 0.5, bell = true)
    }

    private fun tickRunning(dt: Double) {
        val p = profile ?: run { stop(); return }
        phaseElapsed += dt
        val length = p.durations[phaseIndex].toDouble()
        if (phaseElapsed >= length) {
            val carry = phaseElapsed - length // il resto passa alla fase successiva: zero deriva
            finishedSeconds += length
            val next = nextPhase(phaseIndex, cycle)
            if (next != null) {
                startPhase(next.first, next.second)
                phaseElapsed = carry
            } else {
                complete()
            }
            return
        }
        phaseProgress = (phaseElapsed / length).toFloat()
        sessionProgress = min((finishedSeconds + phaseElapsed) / maxOf(p.totalSeconds, 1), 1.0).toFloat()
        val left = ceil(length - phaseElapsed).toInt()
        if (left != secondsLeft) {
            secondsLeft = left
            if (p.soundEnabled && p.tickEnabled) ToneGenerator.play(p.beepSound)
        }
    }

    private fun complete() {
        val p = profile ?: run { stop(); return }
        stopTicker()
        val run = Run(p, startedAt, System.currentTimeMillis(), p.totalSeconds.toDouble(), p.cycles, true)
        resetValues()
        state = State.IDLE
        completion = Completion(p.name, p.cycles, p.totalSeconds)
        if (p.hapticsEnabled) Haptics.success()
        if (p.soundEnabled) ToneGenerator.play(p.tinSound, 1.0, bell = true)
        onFinished(run)
    }

    private fun resetValues() {
        phaseIndex = 0
        cycle = 1
        phaseElapsed = 0.0
        finishedSeconds = 0.0
        countdownElapsed = 0.0
        phaseProgress = 0f
        sessionProgress = 0f
        countdownLeft = COUNTDOWN_SECONDS
        secondsLeft = profile?.inhale ?: 0
    }

    private fun playCountdownBeep() {
        val p = profile ?: return
        if (p.soundEnabled) ToneGenerator.play(p.beepSound)
    }

    /** Trova la prossima fase con durata > 0 (saltando quelle a 0 s). Null quando la sessione è finita. */
    private fun nextPhase(after: Int, cycle: Int): Pair<Int, Int>? {
        val p = profile ?: return null
        var i = after
        var c = cycle
        repeat(sequence.size) {
            i += 1
            if (i >= sequence.size) { i = 0; c += 1 }
            if (c > p.cycles) return null
            if (p.durations[i] > 0) return i to c
        }
        return null
    }
}

// MARK: - Motore del cronometro di apnea
//
// Un tocco avvia, un tocco ferma, il tocco successivo riparte da zero nella stessa sessione.
// Quando il tempo supera quello del tentativo precedente parte il segnale (suono e/o vibrazione).
// Il tempo è calcolato dall'orologio di sistema, quindi resta esatto anche se l'app va in secondo piano.

class ApneaEngine(private val scope: CoroutineScope) {
    enum class State { IDLE, HOLDING, RESTING }

    var state by mutableStateOf(State.IDLE); private set
    /** Tentativo in corso, oppure l'ultimo fermato. */
    var elapsed by mutableStateOf(0.0); private set
    /** Recupero dopo l'ultimo tentativo. */
    var restSeconds by mutableStateOf(0); private set
    var attempts by mutableStateOf<List<ApneaAttempt>>(emptyList()); private set
    var beatTarget by mutableStateOf(false); private set

    var soundEnabled by mutableStateOf(Prefs.sp.getBoolean(Prefs.APNEA_SOUND, true))
    var hapticsEnabled by mutableStateOf(Prefs.sp.getBoolean(Prefs.APNEA_HAPTICS, true))

    private var sessionStart = 0L
    /** Inizio della fase in corso: orologio di sistema (per i dati) e monotono (per le durate). */
    private var phaseStartWall = 0L
    private var phaseStartMono = 0L
    private var lastTap = 0L
    /** Recupero appena concluso: finisce nel tentativo che parte ora. */
    private var pendingRest: Double? = null
    private var ticker: Job? = null

    /** Il tempo da superare: quello del tentativo precedente. */
    val target: Double? get() = attempts.lastOrNull()?.duration
    val best: Double? get() = attempts.maxOfOrNull { it.duration }

    fun toggleSound() {
        soundEnabled = !soundEnabled
        Prefs.sp.edit().putBoolean(Prefs.APNEA_SOUND, soundEnabled).apply()
    }

    fun toggleHaptics() {
        hapticsEnabled = !hapticsEnabled
        Prefs.sp.edit().putBoolean(Prefs.APNEA_HAPTICS, hapticsEnabled).apply()
    }

    fun tap() {
        val now = SystemClock.elapsedRealtime()
        // Evita che un doppio tocco involontario fermi subito il cronometro.
        if (now - lastTap <= 350) return
        lastTap = now
        when (state) {
            State.IDLE -> {
                attempts = emptyList()
                pendingRest = null
                sessionStart = System.currentTimeMillis()
                beginHold()
                startTicker()
            }
            State.HOLDING -> finishHold()
            State.RESTING -> {
                // Il recupero tra due tentativi si registra solo quando ne parte uno nuovo.
                pendingRest = (now - phaseStartMono) / 1000.0
                beginHold()
            }
        }
    }

    /** Chiude la sessione. Restituisce null se non c'è nessun tentativo da salvare. */
    fun endSession(): ApneaSession? {
        if (state == State.HOLDING) finishHold()
        ticker?.cancel()
        ticker = null
        val result = if (attempts.isEmpty()) null else ApneaSession(start = sessionStart, end = System.currentTimeMillis(), attempts = attempts)
        state = State.IDLE
        attempts = emptyList()
        elapsed = 0.0
        restSeconds = 0
        beatTarget = false
        pendingRest = null
        return result
    }

    private fun beginHold() {
        phaseStartWall = System.currentTimeMillis()
        phaseStartMono = SystemClock.elapsedRealtime()
        elapsed = 0.0
        beatTarget = false
        state = State.HOLDING
        if (hapticsEnabled) Haptics.phaseChange()
    }

    private fun finishHold() {
        val duration = (SystemClock.elapsedRealtime() - phaseStartMono) / 1000.0
        val beat = target?.let { duration > it } ?: false
        attempts = attempts + ApneaAttempt(start = phaseStartWall, duration = duration, beatPrevious = beat, restBefore = pendingRest)
        pendingRest = null
        elapsed = duration
        phaseStartWall = System.currentTimeMillis()
        phaseStartMono = SystemClock.elapsedRealtime()
        restSeconds = 0
        state = State.RESTING
        if (hapticsEnabled) Haptics.phaseChange()
    }

    private fun startTicker() {
        ticker?.cancel()
        ticker = scope.launch {
            while (isActive) {
                delay(50)
                tick()
            }
        }
    }

    private fun tick() {
        val now = SystemClock.elapsedRealtime()
        when (state) {
            State.HOLDING -> {
                elapsed = (now - phaseStartMono) / 1000.0
                val t = target
                if (t != null && !beatTarget && elapsed > t) {
                    beatTarget = true
                    signalBeat()
                }
            }
            State.RESTING -> {
                val seconds = ((now - phaseStartMono) / 1000).toInt()
                if (seconds != restSeconds) restSeconds = seconds
            }
            State.IDLE -> {}
        }
    }

    private fun signalBeat() {
        if (soundEnabled) {
            // Due note ascendenti: si riconoscono anche a occhi chiusi.
            ToneGenerator.play(880, 0.3, bell = true)
            ToneGenerator.play(1320, 0.6, bell = true)
        }
        if (hapticsEnabled) Haptics.success()
    }
}

// MARK: - Stato dell'app

/**
 * Vive sopra le schede: storico, timer e sessioni non si perdono cambiando scheda o lingua.
 */
class AppViewModel(application: Application) : AndroidViewModel(application) {
    val store = HistoryStore(application)
    val breathing = BreathingEngine(viewModelScope)
    val apnea = ApneaEngine(viewModelScope)

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    var profiles by mutableStateOf<List<BreathingProfile>>(emptyList()); private set
    var selectedIndex by mutableStateOf(0); private set
    var toast by mutableStateOf<Toast?>(null)

    val selectedProfile: BreathingProfile? get() = profiles.getOrNull(selectedIndex)

    companion object {
        /** Le sessioni più brevi (prove, avvii per sbaglio) non finiscono nello storico. */
        const val MIN_SAVED_SECONDS = 20.0
    }

    init {
        // Dati assenti -> timer di esempio. Lista vuota salvata volontariamente -> resta vuota.
        val raw = Prefs.sp.getString(Prefs.PROFILES, null)
        profiles = if (raw == null) BreathingProfile.defaults()
        else runCatching { json.decodeFromString(ListSerializer(BreathingProfile.serializer()), raw) }.getOrElse { BreathingProfile.defaults() }
        val saved = Prefs.sp.getString(Prefs.SELECTED_PROFILE, null)
        selectedIndex = profiles.indexOfFirst { it.id == saved }.takeIf { it >= 0 } ?: 0
        breathing.onFinished = { record(it) }
    }

    private fun saveProfiles() {
        Prefs.sp.edit()
            .putString(Prefs.PROFILES, json.encodeToString(ListSerializer(BreathingProfile.serializer()), profiles))
            .putString(Prefs.SELECTED_PROFILE, selectedProfile?.id)
            .apply()
    }

    // Sessione di respirazione

    fun primaryAction() {
        val p = selectedProfile ?: return
        when (breathing.state) {
            BreathingEngine.State.IDLE -> breathing.start(p)
            BreathingEngine.State.RUNNING -> breathing.pause()
            BreathingEngine.State.PAUSED -> breathing.resume()
            BreathingEngine.State.COUNTDOWN -> {}
        }
    }

    /** Ferma la sessione, se ce n'è una, e la salva nello storico. */
    fun stopAndRecord() {
        breathing.stop()?.let { record(it) }
    }

    private fun record(run: BreathingEngine.Run) {
        if (run.seconds < MIN_SAVED_SECONDS) return
        store.addBreathing(
            BreathingSession(
                start = run.start, end = run.end, timerName = run.profile.name, pattern = run.profile.durations,
                plannedCycles = run.profile.cycles, completedCycles = run.completedCycles, duration = run.seconds,
                completed = run.completed
            )
        )
        // Quella completata ha già il suo avviso in alto.
        if (!run.completed) toast = Toast(AppIcons.check, L("Sessione salvata nello storico", "Session saved to history"))
    }

    fun toggleSound() {
        val p = selectedProfile ?: return
        val enabled = !p.soundEnabled
        replaceProfile(selectedIndex, p.copy(soundEnabled = enabled))
        breathing.setSound(enabled)
        toast = Toast(if (enabled) AppIcons.soundOn else AppIcons.soundOff, if (enabled) L("Suono attivato", "Sound on") else L("Suono disattivato", "Sound off"))
    }

    // Timer

    private fun replaceProfile(index: Int, profile: BreathingProfile) {
        profiles = profiles.toMutableList().also { it[index] = profile }
        saveProfiles()
    }

    fun selectProfile(index: Int) {
        if (index !in profiles.indices) return
        stopAndRecord()
        selectedIndex = index
        saveProfiles()
    }

    /** Salva un timer nuovo (editingIndex null) o modificato. */
    fun commitProfile(profile: BreathingProfile, editingIndex: Int?): Boolean {
        val clean = profile.copy(name = profile.name.trim())
        if (clean.name.isEmpty() || clean.cycleSeconds <= 0) return false
        stopAndRecord()
        if (editingIndex != null && editingIndex in profiles.indices) {
            profiles = profiles.toMutableList().also { it[editingIndex] = clean }
            selectedIndex = editingIndex
        } else {
            profiles = profiles + clean
            selectedIndex = profiles.size - 1
        }
        saveProfiles()
        return true
    }

    fun duplicateProfile(index: Int) {
        val original = profiles.getOrNull(index) ?: return
        val copy = original.copy(id = newId(), name = L("${original.name} (copia)", "${original.name} (copy)"))
        profiles = profiles.toMutableList().also { it.add(index + 1, copy) }
        if (selectedIndex > index) selectedIndex += 1
        saveProfiles()
        toast = Toast(AppIcons.duplicate, L("Timer duplicato", "Timer duplicated"))
    }

    fun deleteProfile(index: Int) {
        if (index !in profiles.indices) return
        stopAndRecord()
        val selectedId = selectedProfile?.id
        profiles = profiles.toMutableList().also { it.removeAt(index) }
        val newIndex = profiles.indexOfFirst { it.id == selectedId }
        selectedIndex = if (newIndex >= 0) newIndex else selectedIndex.coerceIn(0, maxOf(profiles.size - 1, 0))
        saveProfiles()
    }

    fun restoreDefaults() {
        profiles = BreathingProfile.defaults()
        selectedIndex = 0
        saveProfiles()
    }

    // Apnea

    fun endApneaSession() {
        val session = apnea.endSession() ?: return
        store.add(session)
        toast = Toast(AppIcons.check, L("Sessione salvata nello storico", "Session saved to history"))
    }

    override fun onCleared() {
        stopAndRecord()
        ToneGenerator.stop()
    }
}
