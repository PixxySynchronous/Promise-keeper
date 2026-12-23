package com.satyam.whatsappbot

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.text.style.TextAlign
import kotlinx.coroutines.launch
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * The 2.0 tour, shown instead of the What's new list after updating to 2.0, and from Settings → What it can do.
 * Swipeable pages: the 1.4 look turning into the new one, three scenes of reminders at a place (arriving, leaving a
 * saved place, leaving wherever you are), then the rest of 2.0 and a button for the full list.
 *
 * The messages are checked against the detector in PlaceTest, so the tour never shows something that doesn't work.
 */
object WhatsNewTour {
    /** The release this tour belongs to; other releases keep the plain list. */
    const val VERSION_CODE = 14

    enum class Move { ARRIVE, LEAVE, LEAVE_HERE }

    data class Scene(val title: String, val message: String, val chip: String, val place: String, val move: Move, val notice: String, val caption: String)

    val scenes = listOf(
        Scene(
            "Reminders at a place", "I'll call mom once I reach home", "When you reach Home", "Home", Move.ARRIVE,
            "You reached Home", "Save your places with the pin button at the top."
        ),
        Scene(
            "Or when you leave", "I'll send the notes when I leave office", "When you leave Office", "Office", Move.LEAVE,
            "You left Office", "Hinglish works too: \"office se nikal ke bhejta hu\"."
        ),
        Scene(
            "Just \"when I leave\"", "ok I'll call you when I leave", "When you leave here", "Here", Move.LEAVE_HERE,
            "You left", "It means wherever you are when you say it. No saved place needed."
        )
    )

    /** The rest of 2.0 as headings; the details are in WhatsNew.releases. */
    val more = listOf(
        "Switches itself off for UPI payments",
        "More customization options",
        "Quality of life improvements"
    )

    fun covers(releases: List<WhatsNew.Release>) = releases.any { it.versionCode == VERSION_CODE }
}

private const val SCENE_MILLIS = 6400

/**
 * Full screen, over whatever is behind it. [withOpening] plays the pinky promise first (from the Features page; after
 * an update it has just played). [seeAll] opens the full list of changes, [done] closes the tour.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun WhatsNewTourScreen(seeAll: () -> Unit, done: () -> Unit, withOpening: Boolean = false) {
    var opening by remember { mutableStateOf(withOpening) }
    if (opening) {
        BackHandler(onBack = done)
        OpeningAnimation { opening = false }
        return
    }
    // Pages: the new look, the three place scenes, then the rest.
    val last = WhatsNewTour.scenes.size + 1
    val pager = rememberPagerState { last + 1 }
    val scope = rememberCoroutineScope()
    val page = pager.targetPage
    BackHandler { if (pager.currentPage > 0) scope.launch { pager.animateScrollToPage(pager.currentPage - 1) } else done() }
    Column(
        modifier = Modifier.fillMaxSize().background(Pinky.Pink)
            // Taps don't fall through to the screen behind.
            .clickable(remember { MutableInteractionSource() }, indication = null) {}
            .systemBarsPadding().padding(vertical = 12.dp)
    ) {
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 22.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("New in 2.0", style = MaterialTheme.typography.titleMedium, color = Color.White.copy(alpha = 0.85f), modifier = Modifier.weight(1f))
            if (page < last) TextButton(onClick = { scope.launch { pager.animateScrollToPage(last) } }) { Text("Skip", color = Color.White) }
        }
        HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(horizontal = 22.dp), pageSpacing = 22.dp) { index ->
            // A page plays when it's swiped to, and again when swiped back to.
            val active = pager.settledPage == index
            when {
                index == 0 -> NewLookPage(active)
                index < last -> PlaceScenePage(WhatsNewTour.scenes[index - 1], active)
                else -> MorePage(active)
            }
        }
        Column(Modifier.padding(horizontal = 22.dp)) {
            Dots(page, last + 1)
            Spacer(Modifier.height(12.dp))
            if (page < last) {
                Text(
                    "Swipe for more  →", style = MaterialTheme.typography.titleSmall, color = Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).wrapContentHeight(), textAlign = TextAlign.Center
                )
            } else {
                SoftButton("See everything new", seeAll, Modifier.fillMaxWidth(), color = Color.White)
                Spacer(Modifier.height(8.dp))
                InkButton("Done", done)
            }
        }
    }
}

/** A pink button on pink would vanish, so the tour's main button is ink. */
@Composable
private fun InkButton(text: String, onClick: () -> Unit) = Button(
    onClick = onClick, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp), shape = RoundedCornerShape(28.dp),
    colors = ButtonDefaults.buttonColors(containerColor = Pinky.Ink, contentColor = Color.White)
) { Text(text, style = MaterialTheme.typography.titleMedium) }

@Composable
private fun Dots(page: Int, count: Int) = Row(
    Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
) {
    repeat(count) {
        Box(Modifier.size(if (it == page) 10.dp else 7.dp).clip(CircleShape).background(if (it == page) Color.White else Color.White.copy(alpha = 0.45f)))
    }
}

/** 0 before [start], 1 after [end], eased in between. Times are in milliseconds of the scene. */
private fun phase(t: Float, start: Int, end: Int) = FastOutSlowInEasing.transform(((t - start) / (end - start)).coerceIn(0f, 1f))

@Composable
private fun PlaceScenePage(scene: WhatsNewTour.Scene, active: Boolean) {
    val time = playOnce(active, SCENE_MILLIS)
    val t = { time.value }

    Column(Modifier.fillMaxSize().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(scene.title, style = MaterialTheme.typography.headlineMedium, color = Color.White)

        // The message, typed out as if sent in WhatsApp.
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
            val typed = (phase(t(), 200, 1700) * scene.message.length).toInt()
            Box(
                Modifier.widthIn(max = 300.dp).graphicsLayer { alpha = phase(t(), 0, 250) }
                    .clip(RoundedCornerShape(18.dp, 18.dp, 4.dp, 18.dp)).background(Color(0xFFDCF8C6)).padding(horizontal = 14.dp, vertical = 9.dp)
            ) {
                // The full text keeps the bubble's size while it types.
                Text(scene.message, style = MaterialTheme.typography.bodyLarge, color = Color.Transparent)
                Text(scene.message.take(typed), style = MaterialTheme.typography.bodyLarge, color = Pinky.Ink)
            }
        }

        // Promise Keeper catches it.
        Row(
            Modifier.graphicsLayer {
                val shown = phase(t(), 1900, 2300)
                alpha = shown
                scaleX = 0.85f + 0.15f * shown
                scaleY = scaleX
                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0.5f)
            }.clip(RoundedCornerShape(20.dp)).background(Pinky.Sunny).padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(PinkyIcons.forPlace(scene.place), contentDescription = null, tint = Pinky.Ink, modifier = Modifier.size(18.dp))
            Text("Reminder: ${scene.chip.replaceFirstChar { it.lowercase() }}", style = MaterialTheme.typography.labelLarge, color = Pinky.Ink)
        }

        // The walk, with the reminder dropping in as the circle is crossed.
        Box(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(26.dp)).background(Pinky.Petal)) {
            PlaceMap(scene, t, Modifier.fillMaxSize())
            val notice = { phase(t(), 4300, 4700) }
            Row(
                Modifier.padding(12.dp).fillMaxWidth().graphicsLayer {
                    alpha = notice()
                    translationY = (1 - notice()) * -40.dp.toPx()
                }.clip(RoundedCornerShape(18.dp)).background(Color.White).padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(PinkyIcons.Bell, contentDescription = null, tint = Pinky.Pink, modifier = Modifier.size(22.dp))
                Column {
                    Text(scene.message, style = MaterialTheme.typography.titleSmall, color = Pinky.Ink, maxLines = 1)
                    Text(scene.notice, style = MaterialTheme.typography.bodySmall, color = Pinky.Plum)
                }
            }
        }

        Text(scene.caption, style = MaterialTheme.typography.bodyMedium, color = Color.White, modifier = Modifier.graphicsLayer { alpha = phase(t(), 4800, 5300) })
    }
}

/**
 * A little map: streets, the place's circle and you walking in or out. Leaving "here" drops the pin where you are
 * first. The dot crosses the circle at about 4.3 s, when the reminder drops in.
 */
@Composable
private fun PlaceMap(scene: WhatsNewTour.Scene, t: () -> Float, modifier: Modifier) {
    val measurer = rememberTextMeasurer()
    val label = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Pinky.Ink)
    Canvas(modifier) {
        val now = t()
        val street = Pinky.Rose.copy(alpha = 0.55f)
        drawLine(street, Offset(0f, size.height * 0.72f), Offset(size.width, size.height * 0.58f), 16.dp.toPx(), StrokeCap.Round)
        drawLine(street, Offset(size.width * 0.34f, 0f), Offset(size.width * 0.44f, size.height), 16.dp.toPx(), StrokeCap.Round)

        val center = Offset(size.width * 0.64f, size.height * 0.62f)
        val radius = minOf(size.width, size.height) * 0.27f
        val outside = if (scene.move == WhatsNewTour.Move.ARRIVE) Offset(size.width * 0.08f, size.height * 0.94f) else Offset(size.width * 0.1f, size.height * 0.3f)
        val inside = center + Offset(-radius * 0.55f, radius * 0.05f)
        val (from, to) = if (scene.move == WhatsNewTour.Move.ARRIVE) outside to inside else inside to outside

        // Leaving "here": the place is made where you stand, so the circle appears around you first.
        val placeShown = if (scene.move == WhatsNewTour.Move.LEAVE_HERE) phase(now, 1900, 2500) else phase(now, 0, 400)
        drawCircle(Pinky.Pink.copy(alpha = 0.12f * placeShown), radius * placeShown, center)
        drawCircle(
            Pinky.Pink.copy(alpha = 0.55f * placeShown), radius * placeShown, center,
            style = Stroke(2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10.dp.toPx(), 7.dp.toPx())))
        )
        drawPin(center, placeShown)
        if (placeShown > 0f) {
            val text = measurer.measure(scene.place, label)
            drawText(text, topLeft = center + Offset(-text.size.width / 2f, 8.dp.toPx()), alpha = placeShown)
        }

        // The walk: about 2.8 to 5.6 s; the crossing is near the middle of the path.
        val walk = phase(now, 2800, 5600)
        val you = from + (to - from) * walk
        drawLine(
            Pinky.Ink.copy(alpha = 0.35f), from, you, 3.dp.toPx(), StrokeCap.Round,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 8.dp.toPx()))
        )
        val pulse = ((now % 1200f) / 1200f)
        drawCircle(Pinky.Ink.copy(alpha = 0.25f * (1 - pulse)), 9.dp.toPx() + 12.dp.toPx() * pulse, you)
        drawCircle(Color.White, 10.dp.toPx(), you)
        drawCircle(Pinky.Ink, 7.dp.toPx(), you)
    }
}

/** A map pin standing on [at], grown by [shown]. */
private fun DrawScope.drawPin(at: Offset, shown: Float) {
    if (shown <= 0f) return
    val r = 11.dp.toPx() * shown
    val head = at - Offset(0f, r * 2.1f)
    val point = androidx.compose.ui.graphics.Path().apply {
        moveTo(head.x - r * 0.8f, head.y + r * 0.55f)
        lineTo(at.x, at.y)
        lineTo(head.x + r * 0.8f, head.y + r * 0.55f)
        close()
    }
    drawPath(point, Pinky.Pink)
    drawCircle(Pinky.Pink, r, head)
    drawCircle(Color.White, r * 0.4f, head)
}

/** Milliseconds since the page became [active], up to [millis]; back to 0 when it isn't. */
@Composable
private fun playOnce(active: Boolean, millis: Int): Animatable<Float, AnimationVector1D> {
    val time = remember { Animatable(0f) }
    LaunchedEffect(active) {
        time.snapTo(0f)
        if (active) time.animateTo(millis.toFloat(), tween(millis, easing = LinearEasing))
    }
    return time
}

@Composable
private fun MorePage(active: Boolean) {
    val time = playOnce(active, 2000)
    Column(Modifier.fillMaxSize().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("And more", style = MaterialTheme.typography.headlineMedium, color = Color.White)
        WhatsNewTour.more.forEachIndexed { index, line ->
            Row(
                Modifier.fillMaxWidth().graphicsLayer {
                    val shown = phase(time.value, 150 + index * 200, 600 + index * 200)
                    alpha = shown
                    translationX = (1 - shown) * 30.dp.toPx()
                }.clip(RoundedCornerShape(22.dp)).background(Color.White).padding(horizontal = 18.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(Pinky.Pink))
                Text(line, style = MaterialTheme.typography.titleMedium, color = Pinky.Ink)
            }
        }
        Text(
            "Find all of it later in Settings → What it can do.", style = MaterialTheme.typography.bodyMedium, color = Color.White,
            modifier = Modifier.padding(top = 4.dp).graphicsLayer { alpha = phase(time.value, 900, 1400) }
        )
    }
}

/** The 1.4 look, for the before-and-after page. */
private object OldLook {
    val Background = Color(0xFF100A1C)
    val Surface = Color(0xFF1A1029)
    val Raised = Color(0xFF28153D)
    val Pink = Color(0xFFFF4FA3)
    val Cyan = Color(0xFF42E8FF)
    val Title = Color(0xFFFFD4F1)
    val Text = Color(0xFFFFF2FC)
    val Muted = Color(0xFFC9A9D7)
}

private fun mix(from: Float, to: Float, at: Float) = from + (to - from) * at

/**
 * The home screen as it was in 1.4, turning into today's: a small drawing, not the real screen. It holds the old
 * look for a moment, then everything changes together.
 */
@Composable
private fun NewLookPage(active: Boolean) {
    val time = playOnce(active, 4800)
    val p = { phase(time.value, 1800, 3500) }
    Column(Modifier.fillMaxSize().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("A new look", style = MaterialTheme.typography.headlineMedium, color = Color.White)
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            Box(
                Modifier.fillMaxHeight().aspectRatio(0.52f).clip(RoundedCornerShape(30.dp)).background(Pinky.Ink).padding(6.dp)
            ) {
                LookPhone(p)
            }
        }
        Text(
            "Brighter and simpler. Tap a reminder to see, change or delete it.", style = MaterialTheme.typography.bodyMedium, color = Color.White,
            modifier = Modifier.graphicsLayer { alpha = phase(time.value, 3500, 4000) }
        )
    }
}

@Composable
private fun LookPhone(p: () -> Float) {
    val at = p()
    val ink = lerp(OldLook.Text, Pinky.Ink, at)
    val small = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Bold)
    Column(
        Modifier.fillMaxSize().clip(RoundedCornerShape(24.dp)).background(lerp(OldLook.Background, Pinky.Blush, at)).padding(horizontal = 12.dp).padding(top = 34.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Title: glowing script, then Baloo in ink, with the pin and settings buttons.
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                Text(
                    "Promise Keeper", color = OldLook.Title, maxLines = 1, modifier = Modifier.graphicsLayer { alpha = 1 - at },
                    style = TextStyle(fontSize = 17.sp, fontFamily = FontFamily.Cursive, fontWeight = FontWeight.Bold, shadow = Shadow(OldLook.Pink, Offset.Zero, 14f))
                )
                Text("Promise Keeper", style = MaterialTheme.typography.titleMedium, color = Pinky.Ink, maxLines = 1, modifier = Modifier.graphicsLayer { alpha = at })
            }
            Box {
                Icon(PinkyIcons.Sliders, contentDescription = null, tint = OldLook.Pink, modifier = Modifier.size(16.dp).graphicsLayer { alpha = 1 - at })
                Row(Modifier.graphicsLayer { alpha = at }, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(PinkyIcons.Pin, contentDescription = null, tint = Pinky.Ink, modifier = Modifier.size(16.dp))
                    Icon(PinkyIcons.Sliders, contentDescription = null, tint = Pinky.Ink, modifier = Modifier.size(16.dp))
                }
            }
        }
        // What went away: the "Verify" line and the feature carousel.
        Column(
            Modifier.fillMaxWidth().height((70 * (1 - at)).dp).graphicsLayer { alpha = 1 - at },
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text("Your data never leaves your phone · Verify ›", style = small.copy(fontSize = 8.sp), color = OldLook.Cyan, maxLines = 1)
            Box(Modifier.fillMaxWidth().height(40.dp).clip(RoundedCornerShape(10.dp)).background(OldLook.Raised).padding(8.dp)) {
                Text("Notices your promises", style = small.copy(fontSize = 9.sp), color = OldLook.Muted)
            }
        }
        // Tabs: underlined text, then pills.
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf("To review", "Active 3", "False alarms").forEachIndexed { index, label ->
                val selected = index == 1
                Column(
                    Modifier.weight(if (index == 2) 1.3f else 1f).clip(RoundedCornerShape(mix(0f, 14f, at).dp))
                        .background(if (selected) Pinky.Ink.copy(alpha = at) else Color.Transparent).padding(vertical = 5.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        label, style = small.copy(fontSize = 9.sp), maxLines = 1,
                        color = if (selected) lerp(OldLook.Pink, Color.White, at) else lerp(OldLook.Muted, Pinky.Ink, at)
                    )
                    Box(Modifier.padding(top = 3.dp).fillMaxWidth(0.8f).height(2.dp).background(if (selected) OldLook.Pink.copy(alpha = 1 - at) else Color.Transparent))
                }
            }
        }
        // Reminders: dark list cards, then white tiles.
        listOf("Call mom" to "Today 6 PM", "Send the notes" to "Tomorrow 10 AM", "Pay rent" to "1 Jan").forEach { (title, time) ->
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(mix(8f, 18f, at).dp)).background(lerp(OldLook.Surface, Color.White, at))
                    .padding(horizontal = 10.dp, vertical = mix(7f, 9f, at).dp)
            ) {
                Text(title, style = small.copy(fontSize = 11.sp), color = ink, maxLines = 1)
                Text(time, style = small.copy(fontSize = 9.sp, fontWeight = FontWeight.Medium), color = lerp(OldLook.Muted, Pinky.Pink, at), maxLines = 1)
            }
        }
        Spacer(Modifier.weight(1f))
        // New reminder: a floating button in the corner, then a full-width bar.
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
            Row(
                Modifier.fillMaxWidth(mix(0.62f, 1f, at)).height(32.dp).clip(RoundedCornerShape(mix(10f, 16f, at).dp))
                    .background(lerp(OldLook.Pink, Pinky.Ink, at)),
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
            ) {
                Text("+  New reminder", style = small, color = lerp(Color(0xFF210A2C), Color.White, at), maxLines = 1)
            }
        }
    }
}
