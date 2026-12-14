package io.github.negrimatteo.letsbreathe

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Canvas as BitmapCanvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.min

// MARK: - Design system
//
// Palette: sfondo nero-blu che sfuma in verde abisso, accenti menta, ciano, azzurro e cobalto.
// Le quattro fasi del respiro percorrono la palette dal verde al blu:
//   Inspira (menta) -> Trattieni (ciano) -> Espira (azzurro) -> Trattieni (cobalto)

object AppColors {
    val Night = Color(0xFF02060C)
    val DeepBlue = Color(0xFF061A2E)
    val AbyssGreen = Color(0xFF03241D)

    val Mint = Color(0xFF34F0A1)
    val Cyan = Color(0xFF22D3EE)
    val Azure = Color(0xFF3B9CFF)
    val Cobalt = Color(0xFF4B7BFF)
    /** Rosso dei tasti che fermano una sessione. */
    val Stop = Color(0xFFEF4444)
    val Emerald = Color(0xFF10B981)
    /** Testo scuro sopra i colori chiari. */
    val Ink = Color(0xFF04121C)

    val Stroke = Color.White.copy(alpha = 0.10f)
    val Card = Color.White.copy(alpha = 0.06f)

    val AccentGradient = Brush.linearGradient(listOf(Mint, Cyan))

    // Marchio
    val DeepTop = Color(0xFF02303F)
    val DeepBottom = Color(0xFF020D16)
    val Wordmark = Color(0xFF39C2C0)
    val BrandWhite = Color(0xFFF2F7F6)
}

private val scheme = darkColorScheme(
    primary = AppColors.Mint,
    onPrimary = AppColors.Ink,
    secondary = AppColors.Cyan,
    onSecondary = AppColors.Ink,
    tertiary = AppColors.Azure,
    background = AppColors.Night,
    onBackground = Color.White,
    surface = Color(0xFF0B1B2A),
    onSurface = Color.White,
    surfaceVariant = Color(0xFF13283A),
    onSurfaceVariant = Color.White.copy(alpha = 0.7f),
    surfaceContainer = Color(0xFF0B1B2A),
    surfaceContainerHigh = Color(0xFF10263A),
    surfaceContainerHighest = Color(0xFF163049),
    error = AppColors.Stop,
    outline = Color.White.copy(alpha = 0.25f),
    outlineVariant = AppColors.Stroke,
)

@Composable
fun LetsBreatheTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, content = content)
}

/** Sfondo comune: gradiente verticale con aloni morbidi. L'alone centrale prende il colore della fase. */
@Composable
fun AppBackground(accent: Color = AppColors.Mint, modifier: Modifier = Modifier) {
    val glow by animateColorAsState(accent, tween(800), label = "glow")
    // La parte fissa (gradiente e due aloni) si disegna una volta sola in un'immagine:
    // a ogni frame la GPU copia solo quella, invece di ricalcolare tre sfumature a tutto schermo.
    // Così lo scroll resta fluido anche sui telefoni con una GPU modesta.
    Box(
        modifier
            .fillMaxSize()
            .drawWithCache {
                val w = size.width
                val h = size.height
                val unit = w / 390f
                val bitmap = ImageBitmap(w.toInt().coerceAtLeast(1), h.toInt().coerceAtLeast(1))
                CanvasDrawScope().draw(this, layoutDirection, BitmapCanvas(bitmap), size) {
                    drawRect(Brush.verticalGradient(listOf(AppColors.Night, AppColors.DeepBlue, AppColors.AbyssGreen)))
                    fun blob(color: Color, center: Offset, radius: Float) = drawCircle(
                        Brush.radialGradient(listOf(color, Color.Transparent), center = center, radius = radius),
                        radius = radius, center = center
                    )
                    blob(AppColors.Cobalt.copy(alpha = 0.22f), Offset(w / 2 - 150 * unit, h / 2 - 300 * unit), 260 * unit)
                    blob(AppColors.Emerald.copy(alpha = 0.20f), Offset(w / 2 + 170 * unit, h / 2 + 330 * unit), 290 * unit)
                }
                val glowCenter = Offset(w / 2, h / 2 - 20 * unit)
                val glowRadius = 240 * unit
                onDrawBehind {
                    drawImage(bitmap)
                    // L'unica parte che cambia: l'alone segue il colore della fase.
                    drawCircle(
                        Brush.radialGradient(listOf(glow.copy(alpha = 0.14f), Color.Transparent), center = glowCenter, radius = glowRadius),
                        glowRadius, glowCenter
                    )
                }
            }
    )
}

/** Pulsante rotondo semitrasparente con icona. */
@Composable
fun GlassIconButton(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    tint: Color = Color.White,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Box(
        modifier
            .size(size)
            .alpha(if (enabled) 1f else 0.35f)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.08f))
            .border(1.dp, AppColors.Stroke, CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClickLabel = label, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(size * 0.42f))
    }
}

/** Pulsante principale a capsula con il gradiente menta-ciano. */
@Composable
fun AccentButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, icon: ImageVector? = null, onClick: () -> Unit) {
    Row(
        modifier
            .clip(RoundedCornerShape(50))
            .background(if (enabled) AppColors.AccentGradient else Brush.linearGradient(listOf(Color.White.copy(alpha = 0.12f), Color.White.copy(alpha = 0.12f))))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 22.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(icon, null, tint = AppColors.Ink, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, color = if (enabled) AppColors.Ink else Color.White.copy(alpha = 0.5f), fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
    }
}

/** Le durate delle quattro fasi come piccole pillole colorate (le fasi a 0 s non compaiono). */
@Composable
fun PatternChips(profile: BreathingProfile, modifier: Modifier = Modifier) {
    Row(modifier.semantics { contentDescription = profile.spokenPattern }, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        BreathingAction.entries.forEachIndexed { index, action ->
            val seconds = profile.durations[index]
            if (seconds > 0) {
                Text(
                    "$seconds",
                    color = action.color,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(action.color.copy(alpha = 0.16f))
                        .padding(horizontal = 9.dp, vertical = 3.dp)
                )
            }
        }
    }
}

/** Il cerchio che respira, con l'anello di avanzamento della fase. */
@Composable
fun BreathingOrb(
    color: Color,
    scale: Float,
    ringProgress: Float,
    value: String,
    caption: String,
    modifier: Modifier = Modifier,
    dimmed: Boolean = false,
    scaleDurationMs: Int = 80,
    valueFontScale: Float = 0.2f,
) {
    val animColor by animateColorAsState(color, tween(500), label = "orbColor")
    val animScale by animateFloatAsState(scale, tween(scaleDurationMs), label = "orbScale")
    val dim by animateFloatAsState(if (dimmed) 1f else 0f, tween(300), label = "dim")
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val side = min(min(maxWidth.value, maxHeight.value), 340f).dp
        Canvas(Modifier.size(side)) {
            val s = this.size.minDimension
            val ring = s * 0.92f
            val orb = s * 0.70f
            val c = center
            // alone morbido che respira insieme al cerchio
            val glowR = orb * 0.75f * (0.8f + 0.25f * animScale)
            drawCircle(
                Brush.radialGradient(listOf(animColor.copy(alpha = 0.30f - 0.16f * dim), Color.Transparent), c, glowR),
                radius = glowR, center = c
            )
            // anello: avanzamento della fase corrente
            val stroke = 8.dp.toPx()
            val topLeft = Offset(c.x - ring / 2, c.y - ring / 2)
            drawCircle(Color.White.copy(alpha = 0.08f), radius = ring / 2, center = c, style = Stroke(stroke))
            if (ringProgress > 0f) {
                drawArc(
                    animColor, -90f, 360f * ringProgress.coerceIn(0f, 1f), false,
                    topLeft = topLeft, size = Size(ring, ring), style = Stroke(stroke, cap = StrokeCap.Round)
                )
            }
            // il cerchio che si espande e si contrae
            val r = orb * animScale / 2
            drawCircle(animColor.copy(alpha = 0.26f - 0.12f * dim), radius = r, center = c)
            drawCircle(
                Brush.radialGradient(
                    listOf(Color.White.copy(alpha = 0.26f), Color.Transparent),
                    center = Offset(c.x - r * 0.36f, c.y - r * 0.44f), radius = orb * 0.55f
                ),
                radius = r, center = c
            )
            drawCircle(animColor.copy(alpha = 0.9f - 0.4f * dim), radius = r, center = c, style = Stroke(2.dp.toPx()))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                value,
                color = Color.White,
                fontSize = (side.value * valueFontScale).sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                style = TextStyle(fontFeatureSettings = "tnum")
            )
            Text(caption, color = Color.White.copy(alpha = 0.75f), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

/** Riquadro con un valore grande e un'etichetta. */
@Composable
fun StatTile(title: String, value: String, modifier: Modifier = Modifier, tint: Color = Color.White) {
    Column(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(AppColors.Card)
            .border(1.dp, AppColors.Stroke, RoundedCornerShape(14.dp))
            .padding(vertical = 10.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(value, color = tint, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
            style = TextStyle(fontFeatureSettings = "tnum"))
        Text(title, color = Color.White.copy(alpha = 0.65f), fontSize = 12.sp, maxLines = 1)
    }
}

@Composable
fun StatRow(content: @Composable RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), content = content)
}

/** Riquadro con titolo usato nelle pagine di dettaglio e nelle Info. */
@Composable
fun DetailCard(
    title: String?,
    modifier: Modifier = Modifier,
    trailing: @Composable () -> Unit = {},
    content: @Composable () -> Unit,
) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(AppColors.Card)
            .border(1.dp, AppColors.Stroke, RoundedCornerShape(20.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (title != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, color = Color.White, modifier = Modifier.weight(1f))
                trailing()
            }
        }
        content()
    }
}

@Composable
fun Caption(text: String, modifier: Modifier = Modifier) {
    Text(text, color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp, modifier = modifier)
}

@Composable
fun BrandWordmark(size: Int = 32) {
    Text(
        buildAnnotatedString {
            withStyle(SpanStyle(color = AppColors.BrandWhite, fontWeight = FontWeight.Light)) { append("let's ") }
            withStyle(SpanStyle(color = AppColors.Wordmark, fontWeight = FontWeight.Medium)) { append("breathe") }
        },
        fontSize = size.sp,
        modifier = Modifier.semantics { contentDescription = "Let's Breathe" }
    )
}

// MARK: - Avvisi temporanei

data class Toast(val icon: ImageVector, val text: String, val id: Long = System.nanoTime())

/** Mostra un avviso in basso per un paio di secondi. */
@Composable
fun ToastHost(toast: Toast?, onDone: () -> Unit, bottomPadding: Dp = 110.dp) {
    var visible by androidx.compose.runtime.remember { mutableStateOf<Toast?>(null) }
    LaunchedEffect(toast?.id) {
        if (toast != null) {
            visible = toast
            delay(1800)
            visible = null
            delay(300)
            onDone()
        }
    }
    Box(Modifier.fillMaxSize().padding(bottom = bottomPadding), contentAlignment = Alignment.BottomCenter) {
        AnimatedVisibility(visible != null, enter = fadeIn() + slideInVertically { it }, exit = fadeOut() + slideOutVertically { it }) {
            val t = visible ?: toast
            if (t != null) {
                Row(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color(0xE6102233))
                        .border(1.dp, AppColors.Stroke, RoundedCornerShape(50))
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(t.icon, null, tint = AppColors.Mint, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(t.text, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

/** Titolo grande in cima alle schede. */
@Composable
fun ScreenTitle(text: String, modifier: Modifier = Modifier, subtitle: String? = null) {
    Column(modifier) {
        Text(text, color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.Bold)
        if (subtitle != null) Text(subtitle, color = Color.White.copy(alpha = 0.65f), fontSize = 15.sp)
    }
}

@Composable
fun CenteredText(text: String, modifier: Modifier = Modifier, alpha: Float = 0.7f, size: Int = 15) {
    Text(text, color = Color.White.copy(alpha = alpha), fontSize = size.sp, textAlign = TextAlign.Center, modifier = modifier)
}
