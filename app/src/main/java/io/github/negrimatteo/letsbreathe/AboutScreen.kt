package io.github.negrimatteo.letsbreathe

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.PanTool
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Calendar

// Dati dello sviluppatore, testi legali, consenso iniziale e schermata Informazioni.

object AppInfo {
    const val DEVELOPER = "Matteo Negri"
    const val SUPPORT_EMAIL = "silentmat@proton.me"
    // Pagine pubblicate con GitHub Pages dalla cartella docs del repository negri-matteo/LetsBreathe.
    const val PRIVACY_URL = "https://negri-matteo.github.io/LetsBreathe/privacy"
    const val TERMS_URL = "https://negri-matteo.github.io/LetsBreathe/termini"

    /** Se cambi il testo dell'avviso di sicurezza, aumenta questo numero: il consenso verrà richiesto di nuovo a tutti. */
    const val CONSENT_VERSION = 1

    val version: String get() = L("Versione ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})", "Version ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
    val copyright: String get() = "© ${Calendar.getInstance().get(Calendar.YEAR)} $DEVELOPER"
}

object LegalText {
    /** Regole di sicurezza: compaiono sia nel consenso iniziale sia nelle Info. */
    val safetyPoints: List<String>
        get() = listOf(
            L("Mai in acqua. Non trattenere il respiro in piscina, in vasca o al mare: si può perdere coscienza senza preavviso e annegare.",
                "Never in water. Don't hold your breath in a pool, bathtub or the sea: you can black out without warning and drown."),
            L("Mai da solo. Allenati con qualcuno nelle vicinanze che sappia cosa stai facendo.",
                "Never alone. Train with someone nearby who knows what you are doing."),
            L("Da seduto o sdraiato, su una superficie stabile. Mai in piedi, alla guida o mentre fai altro.",
                "Seated or lying down, on a stable surface. Never standing, driving or while doing anything else."),
            L("Non iperventilare prima di trattenere: aumenta il rischio di svenimento.",
                "Don't hyperventilate before a hold: it increases the risk of fainting."),
            L("Interrompi subito in caso di capogiro, formicolio, vista offuscata o contrazioni intense.",
                "Stop at once if you feel dizzy, tingling, blurred vision or strong contractions."),
            L("Non adatto a chi ha problemi cardiaci, respiratori o di pressione, a chi soffre di epilessia, in gravidanza e ai minori di 18 anni.",
                "Not suitable for people with heart, breathing or blood pressure problems, epilepsy, during pregnancy, or for anyone under 18."),
            L("In caso di dubbi, parlane prima con il tuo medico.", "If in doubt, talk to your doctor first."),
        )

    val medical: String
        get() = L("Questa app non è un dispositivo medico e non fornisce diagnosi, terapie o consigli medici. Serve solo per il benessere personale: non usarla per prendere decisioni sulla tua salute.",
            "This app is not a medical device and does not provide diagnosis, treatment or medical advice. It is intended for personal wellness only: don't use it to make decisions about your health.")

    val privacy: String
        get() = L("Tutti i dati restano su questo dispositivo: lo storico delle sessioni è un file nella memoria dell'app, le impostazioni sono salvate dal sistema. L'app non ha un server, non chiede il permesso di accedere a Internet, non usa pubblicità né strumenti di analisi e non chiede la creazione di un account. I dati escono dal dispositivo solo quando sei tu a esportarli in CSV o a condividerli.",
            "All data stays on this device: session history is a file in the app's storage, and settings are saved by the system. The app has no server, doesn't request internet access, uses no advertising or analytics and doesn't ask you to create an account. Data leaves the device only when you export it as CSV or share it.")
}

fun openUrl(context: Context, url: String) {
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
}

@Composable
fun LanguageSelector(modifier: Modifier = Modifier) {
    SingleChoiceSegmentedButtonRow(modifier) {
        AppLanguage.entries.forEachIndexed { i, language ->
            SegmentedButton(
                selected = Lang.current == language,
                onClick = { Lang.set(language) },
                shape = SegmentedButtonDefaults.itemShape(i, AppLanguage.entries.size),
                colors = SegmentedButtonDefaults.colors(activeContainerColor = AppColors.Mint.copy(alpha = 0.2f), activeContentColor = Color.White,
                    inactiveContainerColor = AppColors.Card, inactiveContentColor = Color.White.copy(alpha = 0.8f))
            ) { Text(language.displayName) }
        }
    }
}

@Composable
private fun Bullet(text: String, size: Int = 13) {
    Row(Modifier.fillMaxWidth()) {
        Box(Modifier.padding(top = 7.dp).size(5.dp).clip(CircleShape).background(AppColors.Mint))
        Spacer(Modifier.width(10.dp))
        Text(text, color = Color.White, fontSize = size.sp)
    }
}

// MARK: - Consenso alla prima apertura

@Composable
fun SafetyConsent(onAccept: () -> Unit) {
    var accepted by remember { mutableStateOf(false) }
    val context = LocalContext.current
    Box(Modifier.fillMaxSize()) {
        AppBackground(AppColors.Cyan)
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 22.dp).padding(top = 28.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(22.dp)
            ) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(18.dp)) {
                    Image(painterResource(R.drawable.brand_mark), null, Modifier.height(110.dp), contentScale = ContentScale.Fit)
                    // La lingua si sceglie subito, prima di leggere le avvertenze.
                    LanguageSelector(Modifier.widthIn(max = 260.dp))
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Warning, null, tint = AppColors.Cyan, modifier = Modifier.size(26.dp))
                        Spacer(Modifier.width(10.dp))
                        Text(L("Prima di iniziare", "Before you start"), color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                    }
                    Text(L("Trattenere il respiro comporta rischi reali. Leggi queste regole: valgono ogni volta che usi l'app.",
                        "Holding your breath carries real risks. Read these rules: they apply every time you use the app."),
                        color = Color.White.copy(alpha = 0.75f), fontSize = 15.sp)
                }
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) { LegalText.safetyPoints.forEach { Bullet(it, 15) } }
                DetailCard(L("Non è un dispositivo medico", "Not a medical device")) {
                    Text(LegalText.medical, color = Color.White.copy(alpha = 0.75f), fontSize = 13.sp)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    Text(L("Informativa privacy", "Privacy policy"), color = AppColors.Mint, fontWeight = FontWeight.SemiBold, fontSize = 13.sp,
                        modifier = Modifier.clickable { openUrl(context, AppInfo.PRIVACY_URL) })
                    Text(L("Termini di servizio", "Terms of service"), color = AppColors.Mint, fontWeight = FontWeight.SemiBold, fontSize = 13.sp,
                        modifier = Modifier.clickable { openUrl(context, AppInfo.TERMS_URL) })
                }
            }
            HorizontalDivider(color = AppColors.Stroke)
            Column(Modifier.background(Color(0xCC0B1B2A)).padding(horizontal = 22.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(Modifier.fillMaxWidth().clickable { accepted = !accepted }, verticalAlignment = Alignment.CenterVertically) {
                    Text(L("Ho letto le avvertenze e accetto i termini di servizio", "I have read the warnings and accept the terms of service"),
                        color = Color.White, fontSize = 13.sp, modifier = Modifier.weight(1f))
                    Checkbox(accepted, { accepted = it }, colors = CheckboxDefaults.colors(checkedColor = AppColors.Mint, checkmarkColor = AppColors.Ink))
                }
                AccentButton(L("Accetto e continuo", "Accept and continue"), Modifier.fillMaxWidth(), enabled = accepted, onClick = onAccept)
            }
        }
    }
}

// MARK: - Informazioni

@Composable
fun AboutScreen(vm: AppViewModel) {
    val store = vm.store
    val context = LocalContext.current
    var showTags by remember { mutableStateOf(false) }
    var confirmWipe by remember { mutableStateOf(false) }
    val count = store.sessions.size + store.breathingSessions.size

    Box(Modifier.fillMaxSize()) {
        AppBackground()
        if (showTags) {
            TagManagerPage(store) { showTags = false }
            return@Box
        }
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(top = 12.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ScreenTitle(L("Informazioni", "About"))
            Column(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(painterResource(R.drawable.brand_square), null, Modifier.size(60.dp).clip(RoundedCornerShape(14.dp)))
                    Spacer(Modifier.width(12.dp))
                    BrandWordmark(28)
                }
                Text(AppInfo.version, color = Color.White.copy(alpha = 0.65f), fontSize = 13.sp)
                Text(L("di ${AppInfo.DEVELOPER}", "by ${AppInfo.DEVELOPER}"), color = Color.White.copy(alpha = 0.8f), fontSize = 15.sp)
            }

            SectionHeader(L("Sicurezza", "Safety"))
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(AppColors.Card).border(1.dp, AppColors.Stroke, RoundedCornerShape(16.dp)).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) { LegalText.safetyPoints.forEach { Bullet(it) } }

            SectionHeader(L("Lingua", "Language"))
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(AppColors.Card).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Language, null, tint = AppColors.Mint)
                Spacer(Modifier.width(12.dp))
                LanguageSelector(Modifier.weight(1f))
            }

            SectionHeader(L("Organizzazione", "Organization"))
            CardGroup {
                ListRow("Tag", icon = Icons.AutoMirrored.Outlined.Label, onClick = { showTags = true }, trailing = {
                    Text("${store.allTags.size}", color = Color.White.copy(alpha = 0.5f), style = tabular)
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Color.White.copy(alpha = 0.3f))
                })
            }
            SectionFooter(L("Rinomina i tag, cambiane il colore o eliminali.", "Rename tags, change their color or delete them."))

            SectionHeader(L("Dati sul dispositivo", "Data on this device"))
            CardGroup {
                ListRow(L("Elimina tutto lo storico", "Delete all history"), icon = Icons.Filled.Delete,
                    tint = if (count == 0) Color.White.copy(alpha = 0.35f) else AppColors.Stop,
                    onClick = if (count == 0) null else ({ confirmWipe = true }))
            }
            val label = when (count) {
                0 -> L("Nessuna sessione salvata", "No sessions saved")
                1 -> L("1 sessione salvata su questo telefono", "1 session saved on this phone")
                else -> L("$count sessioni salvate su questo telefono", "$count sessions saved on this phone")
            }
            SectionFooter(L("$label. Disinstallando l'app i dati vengono rimossi insieme a essa.", "$label. Uninstalling the app removes its data too."))

            SectionHeader(L("Non è un dispositivo medico", "Not a medical device"))
            DetailCard(null) { Text(LegalText.medical, color = Color.White, fontSize = 13.sp) }

            SectionHeader(L("Privacy e dati", "Privacy and data"))
            CardGroup {
                Text(LegalText.privacy, color = Color.White, fontSize = 13.sp, modifier = Modifier.padding(16.dp))
                HorizontalDivider(color = AppColors.Stroke)
                ListRow(L("Informativa privacy completa", "Full privacy policy"), icon = Icons.Filled.PanTool, onClick = { openUrl(context, AppInfo.PRIVACY_URL) })
                ListRow(L("Termini di servizio", "Terms of service"), icon = Icons.Filled.Description, onClick = { openUrl(context, AppInfo.TERMS_URL) })
            }

            SectionHeader(L("Assistenza", "Support"))
            CardGroup {
                ListRow(AppInfo.SUPPORT_EMAIL, icon = Icons.Filled.Email, onClick = { openUrl(context, "mailto:${AppInfo.SUPPORT_EMAIL}") })
            }

            Text(AppInfo.copyright, color = Color.White.copy(alpha = 0.5f), fontSize = 12.sp, modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp))
        }
    }

    if (confirmWipe) {
        ConfirmDialog(
            L("Eliminare tutto lo storico?", "Delete all history?"),
            L("Tutte le sessioni salvate vengono rimosse dal telefono e l'azione non si può annullare.", "All saved sessions will be removed from this phone. This can't be undone."),
            L("Elimina tutto", "Delete all"), onConfirm = store::deleteAll, onDismiss = { confirmWipe = false }
        )
    }
}
