package com.satyam.whatsappbot

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** The "pinky promise" look: colours, Baloo 2, icons and the few shapes every screen is made of. */
object Pinky {
    val Blush = Color(0xFFFFD3E4)
    val Pink = Color(0xFFD61C74)
    val Sunny = Color(0xFFFFD23F)
    val Ink = Color(0xFF3A0A22)
    val Plum = Color(0xFF7A3C5A)
    val Petal = Color(0xFFFFE6F0)
    val Rose = Color(0xFFFFB3D1)
}

@OptIn(ExperimentalTextApi::class)
private fun baloo(weight: FontWeight) = Font(R.font.baloo2, weight, variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)))

private val Baloo = FontFamily(
    baloo(FontWeight.Normal), baloo(FontWeight.Medium), baloo(FontWeight.SemiBold), baloo(FontWeight.Bold), baloo(FontWeight.ExtraBold)
)

private val colors = lightColorScheme(
    primary = Pinky.Pink, onPrimary = Color.White,
    primaryContainer = Pinky.Petal, onPrimaryContainer = Pinky.Ink,
    secondary = Pinky.Pink, onSecondary = Color.White,
    secondaryContainer = Pinky.Pink, onSecondaryContainer = Color.White,
    tertiary = Pinky.Ink, onTertiary = Color.White,
    tertiaryContainer = Pinky.Sunny, onTertiaryContainer = Pinky.Ink,
    background = Pinky.Blush, onBackground = Pinky.Ink,
    surface = Color.White, onSurface = Pinky.Ink,
    surfaceVariant = Pinky.Petal, onSurfaceVariant = Pinky.Plum,
    surfaceTint = Color.White,
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color.White, surfaceContainer = Color.White,
    surfaceContainerHigh = Color.White, surfaceContainerHighest = Pinky.Petal,
    outline = Color(0xFFA8647F), outlineVariant = Color(0xFFF2B8CF),
    error = Color(0xFFB3261E), onError = Color.White
)

private val type = Typography().run {
    fun TextStyle.baloo(weight: FontWeight, size: Int = fontSize.value.toInt()) =
        copy(fontFamily = Baloo, fontWeight = weight, fontSize = size.sp, lineHeight = (size * 1.35f).sp, letterSpacing = 0.sp)
    Typography(
        displayLarge = displayLarge.baloo(FontWeight.ExtraBold), displayMedium = displayMedium.baloo(FontWeight.ExtraBold), displaySmall = displaySmall.baloo(FontWeight.ExtraBold),
        headlineLarge = headlineLarge.baloo(FontWeight.ExtraBold), headlineMedium = headlineMedium.baloo(FontWeight.ExtraBold), headlineSmall = headlineSmall.baloo(FontWeight.ExtraBold, 26),
        titleLarge = titleLarge.baloo(FontWeight.Bold), titleMedium = titleMedium.baloo(FontWeight.Bold, 18), titleSmall = titleSmall.baloo(FontWeight.Bold, 16),
        bodyLarge = bodyLarge.baloo(FontWeight.Medium, 17), bodyMedium = bodyMedium.baloo(FontWeight.Medium, 16), bodySmall = bodySmall.baloo(FontWeight.Medium, 15),
        labelLarge = labelLarge.baloo(FontWeight.Bold, 16), labelMedium = labelMedium.baloo(FontWeight.SemiBold, 14), labelSmall = labelSmall.baloo(FontWeight.SemiBold, 13)
    )
}

@Composable
fun PromiseKeeperTheme(content: @Composable () -> Unit) = MaterialTheme(colorScheme = colors, typography = type) {
    CompositionLocalProvider(LocalContentColor provides Pinky.Ink, content = content)
}

/** Line icons, drawn on a 24-unit grid. */
object PinkyIcons {
    private fun icon(vararg paths: String): ImageVector = ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f).apply {
        paths.forEach {
            addPath(addPathNodes(it), stroke = SolidColor(Color.Black), strokeLineWidth = 2.2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
        }
    }.build()

    private fun circle(x: Float, y: Float, r: Float) = "M${x - r} ${y}a$r $r 0 1 0 ${2 * r} 0a$r $r 0 1 0 ${-2 * r} 0"

    val Bell = icon("M6 16V11a6 6 0 0 1 12 0v5l2 2H4z", "M10 21h4")
    val Pin = icon("M12 21s7-6.2 7-11.5A7 7 0 0 0 5 9.500C5 14.800 12 21 12 21z", circle(12f, 9.5f, 2.5f))
    val Plus = icon("M12 5v14M5 12h14")
    val Sliders = icon("M4 7h9M17 7h3M4 17h3M11 17h9", circle(15f, 7f, 2f), circle(9f, 17f, 2f))
    val Clock = icon(circle(12f, 12f, 8.5f), "M12 7.500V12l3 2")
    val Home = icon("M4 11l8-7 8 7v9H4z", "M10 20v-6h4v6")
    val Back = icon("M15 5l-7 7 7 7")
    val Forward = icon("M9 5l7 7-7 7")
    val Repeat = icon("M5 11a7 7 0 0 1 12-4l2 2M19 5v4h-4", "M19 13a7 7 0 0 1-12 4l-2-2M5 19v-4h4")

    fun forPlace(name: String) = if (name.trim().lowercase() in setOf("home", "ghar", "घर")) Home else Pin
}

/** The main action on a card or screen, in pink. */
@Composable
fun PinkButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, big: Boolean = false) = Button(
    onClick = onClick, modifier = modifier.heightIn(min = if (big) 56.dp else 48.dp), enabled = enabled, shape = RoundedCornerShape(28.dp),
    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp)
) { Text(text, style = if (big) MaterialTheme.typography.titleMedium else MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center) }

/** Everything else you can press: pale pink, or white where it sits on the pink background. */
@Composable
fun SoftButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, color: Color = Pinky.Petal, danger: Boolean = false) = Button(
    onClick = onClick, modifier = modifier.heightIn(min = 48.dp), shape = RoundedCornerShape(24.dp),
    colors = ButtonDefaults.buttonColors(containerColor = color, contentColor = if (danger) MaterialTheme.colorScheme.error else Pinky.Ink),
    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp)
) { Text(text, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center) }

@Composable
fun PinkyCard(modifier: Modifier = Modifier, color: Color = Color.White, onClick: (() -> Unit)? = null, spacing: Int = 8, content: @Composable ColumnScope.() -> Unit) = Column(
    modifier = modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(color)
        .then(if (onClick == null) Modifier else Modifier.clickable(role = Role.Button, onClick = onClick))
        .padding(horizontal = 18.dp, vertical = 16.dp),
    verticalArrangement = Arrangement.spacedBy(spacing.dp), content = content
)

/** A row of choices where exactly one is picked. */
@Composable
fun <T> Choices(options: List<Pair<T, String>>, selected: T, pick: (T) -> Unit, modifier: Modifier = Modifier, onBackground: Boolean = false) = Row(
    modifier = modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)
) {
    options.forEach { (value, label) -> Choice(label, value == selected, { pick(value) }, Modifier.weight(1f), onBackground) }
}

@Composable
fun Choice(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, onBackground: Boolean = false) = Box(
    modifier = modifier.clip(RoundedCornerShape(24.dp))
        .background(if (selected) Pinky.Pink else if (onBackground) Color.White else Pinky.Petal)
        .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
        .heightIn(min = 48.dp).padding(horizontal = 12.dp, vertical = 8.dp),
    contentAlignment = Alignment.Center
) {
    Text(label, style = MaterialTheme.typography.labelLarge, color = if (selected) Color.White else Pinky.Ink, textAlign = TextAlign.Center)
}

/** "‹ Title" at the top of every screen that isn't the home screen. */
@Composable
fun ScreenTitle(title: String, back: (() -> Unit)?) = Row(
    modifier = Modifier.fillMaxWidth().padding(start = if (back == null) 20.dp else 8.dp, end = 20.dp, top = 10.dp, bottom = 6.dp),
    verticalAlignment = Alignment.CenterVertically
) {
    if (back != null) IconButton(onClick = back) { Icon(PinkyIcons.Back, contentDescription = "Back") }
    Text(title, style = MaterialTheme.typography.headlineSmall, color = Pinky.Ink, modifier = Modifier.semantics { heading() })
}

/** One line of Settings: a title, an explanation and something at the end. */
@Composable
fun SettingRow(title: String, text: String = "", onClick: (() -> Unit)? = null, end: @Composable () -> Unit = {}) = Row(
    modifier = Modifier.fillMaxWidth().then(if (onClick == null) Modifier else Modifier.clickable(role = Role.Button, onClick = onClick)).heightIn(min = 56.dp).padding(vertical = 4.dp),
    horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically
) {
    Column(Modifier.weight(1f)) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        if (text.isNotEmpty()) Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    end()
}
