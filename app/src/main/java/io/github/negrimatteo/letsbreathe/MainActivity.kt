package io.github.negrimatteo.letsbreathe

import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        Prefs.init(applicationContext)
        Haptics.init(applicationContext)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)
        setContent {
            LetsBreatheTheme { AppRoot() }
        }
    }
}

private enum class Tab { BREATHE, APNEA, HISTORY, INFO }

/** Radice dell'app: splash, consenso iniziale e quattro schede (Respira, Apnea, Storico, Info). */
@Composable
private fun AppRoot(vm: AppViewModel = viewModel()) {
    var tab by rememberSaveable { mutableStateOf(Tab.BREATHE) }
    var showSplash by rememberSaveable { mutableStateOf(true) }
    var consent by remember { mutableIntStateOf(Prefs.sp.getInt(Prefs.CONSENT, 0)) }
    val needsConsent = consent < AppInfo.CONSENT_VERSION

    LaunchedEffect(Unit) {
        delay(2500)
        showSplash = false
    }

    fun select(newTab: Tab) {
        // Uscendo dalla scheda Respira la sessione finisce e si salva.
        if (tab == Tab.BREATHE && newTab != Tab.BREATHE) vm.stopAndRecord()
        tab = newTab
    }

    Box(Modifier.fillMaxSize().background(AppColors.Night)) {
        // Avvertenze di sicurezza: si accettano una volta, prima di poter usare l'app.
        // Finché servono, le schede non vengono nemmeno create: sotto non c'è niente da disegnare
        // e i tocchi non possono finire su una scheda nascosta.
        if (needsConsent) {
            SafetyConsent {
                Prefs.sp.edit().putInt(Prefs.CONSENT, AppInfo.CONSENT_VERSION).apply()
                consent = AppInfo.CONSENT_VERSION
            }
        } else Scaffold(
            containerColor = Color.Transparent,
            bottomBar = {
                NavigationBar(containerColor = Color(0xF202060C), tonalElevation = 0.dp) {
                    val items = listOf(
                        Tab.BREATHE to (L("Respira", "Breathe") to AppIcons.breathe),
                        Tab.APNEA to ("Apnea" to AppIcons.apnea),
                        Tab.HISTORY to (L("Storico", "History") to AppIcons.history),
                        Tab.INFO to ("Info" to AppIcons.info),
                    )
                    items.forEach { (t, labelIcon) ->
                        NavigationBarItem(
                            selected = tab == t,
                            onClick = { select(t) },
                            icon = { Icon(labelIcon.second, null) },
                            label = { Text(labelIcon.first) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = AppColors.Mint,
                                selectedTextColor = AppColors.Mint,
                                indicatorColor = AppColors.Mint.copy(alpha = 0.14f),
                                unselectedIconColor = Color.White.copy(alpha = 0.55f),
                                unselectedTextColor = Color.White.copy(alpha = 0.55f),
                            )
                        )
                    }
                }
            }
        ) { padding ->
            Box(Modifier.fillMaxSize()) {
                // Ogni scheda disegna il proprio sfondo: qui non serve un secondo strato.
                Box(Modifier.fillMaxSize().padding(padding)) {
                    when (tab) {
                        Tab.BREATHE -> BreathingScreen(vm)
                        Tab.APNEA -> ApneaScreen(vm)
                        Tab.HISTORY -> HistoryScreen(vm)
                        Tab.INFO -> AboutScreen(vm)
                    }
                }
                ToastHost(vm.toast, onDone = { vm.toast = null }, bottomPadding = padding.calculateBottomPadding() + 110.dp)
            }
        }

        AnimatedVisibility(showSplash, enter = fadeIn(), exit = fadeOut(tween(450))) {
            Splash(onTap = { showSplash = false })
        }
    }
}

/** Il logo "risale verso la luce": il sub sale in un secondo verso la superficie. */
@Composable
private fun Splash(onTap: () -> Unit) {
    val rise = remember { Animatable(0f) }
    val textAlpha = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        launch { rise.animateTo(1f, tween(1000, easing = CubicBezierEasing(0.22f, 0.61f, 0.36f, 1f))) }
        delay(600)
        textAlpha.animateTo(1f, tween(700))
    }
    Box(
        Modifier.fillMaxSize()
            .background(Brush.verticalGradient(listOf(AppColors.DeepTop, AppColors.DeepBottom)))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onTap),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(18.dp)) {
            Box(Modifier.size(230.dp)) {
                Image(painterResource(R.drawable.splash_water), null, Modifier.fillMaxSize())
                Image(
                    painterResource(R.drawable.splash_diver), "Let's Breathe",
                    Modifier.fillMaxSize().graphicsLayer {
                        translationY = (1f - rise.value) * 40f / 240f * size.height
                        alpha = rise.value
                    }
                )
            }
            BrandWordmark(32)
            Text(L("Respira, trattieni, migliora", "Breathe, hold, improve"), color = Color.White.copy(alpha = 0.7f), fontSize = 16.sp,
                modifier = Modifier.padding(top = 8.dp).alpha(textAlpha.value))
        }
    }
}
