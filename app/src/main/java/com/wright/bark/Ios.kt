package com.wright.bark

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

// MIT License — Copyright (c) 2018 Feng (Finb/Bark).
// UIKit behaviours Bark gets for free on iOS, rebuilt in Compose:
// navigation push/pop + edge swipe back, large-title navigation bar, rubber-band
// scrolling, cell highlight, swipe actions, UIAlertController alert/action sheet,
// and the segmented control used on the Home example card.

/** Approximation of UINavigationController's push curve. */
val IosNavEasing = CubicBezierEasing(0.2f, 0.9f, 0.25f, 1f)
const val IOS_NAV_MS = 350

// ------------------------------------------------------------ push / pop

/**
 * Hosts a pushed page over [base]: slides in from the right, the base moves
 * 30% left and dims (UIKit parallax). Pops with the back button, an edge swipe
 * from the left 24dp, or Android's (predictive) back gesture.
 */
@Composable
fun IosPushHost(
    page: String?,
    onPopped: () -> Unit,
    base: @Composable () -> Unit,
    content: @Composable (String) -> Unit
) {
    val c = LocalBark.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val width = with(density) { maxWidth.toPx() }
        val offset = remember { Animatable(width) }
        var shown by remember { mutableStateOf<String?>(null) }
        val scope = rememberCoroutineScope()

        LaunchedEffect(page) {
            if (page != null) {
                if (shown != page) { shown = page; offset.snapTo(width) }
                offset.animateTo(0f, tween(IOS_NAV_MS, easing = IosNavEasing))
            } else if (shown != null) {
                offset.animateTo(width, tween(IOS_NAV_MS, easing = IosNavEasing))
                shown = null
            }
        }
        PredictiveBackHandler(enabled = page != null) { progress ->
            try {
                progress.collect { e -> offset.snapTo(e.progress * width) }
                onPopped()
            } catch (e: CancellationException) {
                scope.launch { offset.animateTo(0f, tween(250, easing = IosNavEasing)) }
                throw e
            }
        }

        val pushed = shown != null
        val progress = if (pushed) (1f - offset.value / width).coerceIn(0f, 1f) else 0f
        Box(Modifier.fillMaxSize().graphicsLayer { translationX = -0.3f * width * progress }) {
            base()
            if (pushed) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.1f * progress)))
        }
        val p = shown
        if (p != null) {
            Box(
                Modifier.fillMaxSize()
                    .graphicsLayer { translationX = offset.value }
                    .background(c.background)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() }, indication = null
                    ) { }
            ) {
                content(p)
                // Left-edge swipe back (UIScreenEdgePanGestureRecognizer).
                Box(
                    Modifier.width(24.dp).fillMaxHeight().pointerInput(width) {
                        var velocity = 0f
                        var lastTime = 0L
                        detectHorizontalDragGestures(
                            onDragStart = { velocity = 0f; lastTime = System.nanoTime() },
                            onDragEnd = {
                                if (offset.value > width * 0.33f || velocity > 1200f) onPopped()
                                else scope.launch { offset.animateTo(0f, tween(250, easing = IosNavEasing)) }
                            },
                            onDragCancel = {
                                scope.launch { offset.animateTo(0f, tween(250, easing = IosNavEasing)) }
                            }
                        ) { change, dx ->
                            change.consume()
                            val now = System.nanoTime()
                            val dt = (now - lastTime).coerceAtLeast(1L) / 1e9f
                            velocity = dx / dt; lastTime = now
                            scope.launch { offset.snapTo((offset.value + dx).coerceIn(0f, width)) }
                        }
                    }
                )
                // Shadow on the incoming page's left edge.
                Box(
                    Modifier.width(10.dp).fillMaxHeight().offset(x = (-10).dp)
                        .background(
                            Brush.horizontalGradient(
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.08f * (1 - progress / 2)))
                            )
                        )
                )
            }
        }
    }
}

// ------------------------------------------------------------ navigation bar

/** Large title height (UINavigationBar large title area). */
val IosLargeTitleHeight = 52.dp

/** 0 → large title visible, 1 → collapsed inline bar. */
@Composable
fun collapseFraction(scrollPx: Float): Float {
    val h = with(LocalDensity.current) { IosLargeTitleHeight.toPx() }
    return ((scrollPx - h * 0.55f) / (h * 0.35f)).coerceIn(0f, 1f)
}

/**
 * Pinned 44dp navigation bar drawn over the scroll content. Buttons are always
 * visible; the inline 17sp semibold title, translucent bar background and
 * hairline fade in as the large title scrolls under it.
 */
@Composable
fun IosNavBar(
    title: String,
    fraction: Float,
    modifier: Modifier = Modifier,
    leading: (@Composable RowScope.() -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null
) {
    val c = LocalBark.current
    Box(
        modifier.fillMaxWidth()
            .background(c.background.copy(alpha = 0.94f * fraction))
    ) {
        Box(Modifier.statusBarsPadding().fillMaxWidth().height(44.dp)) {
            Text(
                title, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = c.text,
                maxLines = 1, textAlign = TextAlign.Center,
                modifier = Modifier.align(Alignment.Center).widthIn(max = 220.dp)
                    .graphicsLayer { alpha = fraction }
            )
            if (leading != null) Row(
                Modifier.align(Alignment.CenterStart).padding(start = 16.dp),
                verticalAlignment = Alignment.CenterVertically, content = leading
            )
            if (trailing != null) Row(
                Modifier.align(Alignment.CenterEnd).padding(end = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp), content = trailing
            )
        }
        Box(
            Modifier.align(Alignment.BottomStart).fillMaxWidth().height(0.33.dp)
                .background(c.border.copy(alpha = fraction))
        )
    }
}

/** Space the pinned bar occupies at the top of scroll content. */
@Composable
fun IosNavBarSpacer() {
    Spacer(Modifier.statusBarsPadding().height(44.dp))
}

/** The 34sp bold large title row inside the scroll content. */
@Composable
fun IosLargeTitle(title: String, modifier: Modifier = Modifier) {
    val c = LocalBark.current
    Box(modifier.fillMaxWidth().height(IosLargeTitleHeight), contentAlignment = Alignment.BottomStart) {
        Text(
            title, fontSize = 34.sp, fontWeight = FontWeight.Bold, color = c.text, maxLines = 1,
            letterSpacing = 0.37.sp, modifier = Modifier.padding(bottom = 6.dp)
        )
    }
}

// ------------------------------------------------------------ rubber band

/**
 * UIScrollView rubber-band bounce for any vertical scrollable child: drags past
 * an edge move the content with growing resistance, flings past an edge
 * overshoot and spring back. (Android's stretch overscroll is turned off.)
 */
@Composable
fun Modifier.iosBounce(): Modifier {
    val scope = rememberCoroutineScope()
    var off by remember { mutableFloatStateOf(0f) }
    var settle by remember { mutableStateOf<Job?>(null) }
    val connection = remember {
        object : NestedScrollConnection {
            fun resist(delta: Float): Float {
                val r = (1f - abs(off) / 900f).coerceIn(0.12f, 1f) * 0.55f
                return delta * r
            }

            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput || off == 0f) return Offset.Zero
                settle?.cancel()
                val next = off + available.y
                // Dragging back toward the resting position: undo the stretch first.
                return if (off > 0f && available.y < 0f || off < 0f && available.y > 0f) {
                    if ((off > 0f && next < 0f) || (off < 0f && next > 0f)) {
                        val used = -off; off = 0f; Offset(0f, used)
                    } else { off = next; Offset(0f, available.y) }
                } else Offset.Zero
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput || available.y == 0f) return Offset.Zero
                settle?.cancel()
                off += resist(available.y)
                return Offset(0f, available.y)
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (off == 0f) return Velocity.Zero
                val start = off
                animate(start, 0f, available.y * 0.2f, spring(dampingRatio = 1f, stiffness = 260f)) { v, _ -> off = v }
                return available
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                if (abs(available.y) < 50f) return Velocity.Zero
                val job = scope.launch {
                    animate(off, 0f, (available.y * 0.35f).coerceIn(-6000f, 6000f),
                        spring(dampingRatio = 1f, stiffness = 220f)) { v, _ -> off = v }
                }
                settle = job
                job.join()
                return available
            }
        }
    }
    return this.nestedScroll(connection).graphicsLayer { translationY = off }
}

// ------------------------------------------------------------ cell highlight

/**
 * UITableViewCell selection highlight: grey background while pressed, fading
 * out over 0.25s after release. No ripple.
 */
@Composable
fun Modifier.iosHighlight(enabled: Boolean = true, onClick: () -> Unit): Modifier {
    val interaction = remember { MutableInteractionSource() }
    var pressed by remember { mutableStateOf(false) }
    LaunchedEffect(interaction) {
        interaction.interactions.collect {
            when (it) {
                is PressInteraction.Press -> pressed = true
                is PressInteraction.Release, is PressInteraction.Cancel -> pressed = false
            }
        }
    }
    val c = LocalBark.current
    val bg by animateColorAsState(
        if (pressed) c.highlight else c.highlight.copy(alpha = 0f),
        animationSpec = if (pressed) tween(0) else tween(250), label = "cellHighlight"
    )
    return this.background(bg).clickable(
        interactionSource = interaction, indication = null, enabled = enabled, onClick = onClick
    )
}

// ------------------------------------------------------------ swipe actions

data class IosSwipeAction(val label: String, val color: Color, val onClick: () -> Unit)

/**
 * UITableView trailing swipe actions: drag left to reveal buttons (74dp each),
 * release past half to keep them open, full swipe performs the first
 * (right-most) action. [actions] are listed right to left, like UIKit.
 */
@Composable
fun IosSwipeRow(
    actions: List<IosSwipeAction>,
    shape: RoundedCornerShape = RoundedCornerShape(10.dp),
    content: @Composable () -> Unit
) {
    val density = LocalDensity.current
    val btn = with(density) { 74.dp.toPx() }
    val open = btn * actions.size
    val offset = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    var rowWidth by remember { mutableFloatStateOf(1f) }
    val springSpec = spring<Float>(dampingRatio = 0.9f, stiffness = Spring.StiffnessMediumLow)
    Box(Modifier.fillMaxWidth().onSizeChanged { rowWidth = it.width.toFloat() }.clip(shape)) {
        if (offset.value < 0f) {
            Row(Modifier.matchParentSize(), horizontalArrangement = Arrangement.End) {
                // Buttons share the revealed width, as UIKit does while dragging.
                val each = with(density) { (-offset.value / actions.size).toDp() }
                actions.reversed().forEach { a ->
                    Box(
                        Modifier.width(each).fillMaxHeight().background(a.color)
                            .clickable { scope.launch { offset.animateTo(0f, springSpec) }; a.onClick() },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(a.label, fontSize = 15.sp, color = Color.White, maxLines = 1, softWrap = false)
                    }
                }
            }
        }
        Box(
            Modifier.offset { IntOffset(offset.value.roundToInt(), 0) }
                .pointerInput(actions.size) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            scope.launch {
                                when {
                                    -offset.value > rowWidth * 0.6f -> {
                                        offset.animateTo(-rowWidth, tween(200))
                                        actions.first().onClick()
                                        offset.snapTo(0f)
                                    }
                                    -offset.value > open / 2 -> offset.animateTo(-open, springSpec)
                                    else -> offset.animateTo(0f, springSpec)
                                }
                            }
                        }
                    ) { change, dx ->
                        val next = offset.value + dx
                        if (next > 0f && offset.value >= 0f) return@detectHorizontalDragGestures
                        change.consume()
                        scope.launch { offset.snapTo(next.coerceIn(-rowWidth, 0f)) }
                    }
                }
        ) { content() }
    }
}


// ------------------------------------------------------------ alerts

enum class IosButtonRole { Default, Cancel, Destructive }
data class IosAlertButton(val label: String, val role: IosButtonRole = IosButtonRole.Default, val onClick: () -> Unit)

/**
 * UIAlertController(.alert): 270dp, radius 14, centered 17sp semibold title,
 * 13sp message, 44dp buttons separated by hairlines (side by side for two).
 */
@Composable
fun IosAlert(
    onDismiss: () -> Unit,
    title: String?,
    message: String?,
    buttons: List<IosAlertButton>,
    content: (@Composable () -> Unit)? = null
) {
    val c = LocalBark.current
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.width(270.dp).clip(RoundedCornerShape(14.dp)).background(c.alertBg)
        ) {
            Column(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 19.dp, bottom = 17.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (!title.isNullOrBlank()) Text(
                    title, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = c.text,
                    textAlign = TextAlign.Center
                )
                if (!message.isNullOrBlank()) {
                    if (!title.isNullOrBlank()) Spacer(Modifier.height(2.dp))
                    Text(message, fontSize = 13.sp, color = c.text, textAlign = TextAlign.Center, lineHeight = 16.sp)
                }
                if (content != null) { Spacer(Modifier.height(12.dp)); content() }
            }
            Box(Modifier.fillMaxWidth().height(0.33.dp).background(c.alertSeparator))
            val ordered = if (buttons.size == 2) buttons.sortedBy { if (it.role == IosButtonRole.Cancel) 0 else 1 }
                else buttons.sortedBy { if (it.role == IosButtonRole.Cancel) 1 else 0 }
            if (ordered.size == 2) {
                Row(Modifier.fillMaxWidth().height(44.dp)) {
                    ordered.forEachIndexed { i, b ->
                        if (i == 1) Box(Modifier.width(0.33.dp).fillMaxHeight().background(c.alertSeparator))
                        AlertButton(b, Modifier.weight(1f), onDismiss)
                    }
                }
            } else {
                ordered.forEachIndexed { i, b ->
                    if (i > 0) Box(Modifier.fillMaxWidth().height(0.33.dp).background(c.alertSeparator))
                    AlertButton(b, Modifier.fillMaxWidth(), onDismiss)
                }
            }
        }
    }
}

@Composable
private fun AlertButton(b: IosAlertButton, modifier: Modifier, onDismiss: () -> Unit) {
    val c = LocalBark.current
    Box(
        modifier.height(44.dp).iosHighlight { onDismiss(); b.onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(
            b.label, fontSize = 17.sp,
            fontWeight = if (b.role == IosButtonRole.Cancel) FontWeight.SemiBold else FontWeight.Normal,
            color = if (b.role == IosButtonRole.Destructive) c.systemRed else c.systemBlue
        )
    }
}

/**
 * UIAlertController(.actionSheet): grouped rounded panel at the bottom with a
 * separate Cancel button, sliding up over a dim background.
 */
@Composable
fun IosActionSheet(
    onDismiss: () -> Unit,
    title: String? = null,
    actions: List<IosAlertButton>
) {
    val c = LocalBark.current
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { visible = true }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(
            Modifier.fillMaxSize().clickable(
                interactionSource = remember { MutableInteractionSource() }, indication = null
            ) { onDismiss() },
            contentAlignment = Alignment.BottomCenter
        ) {
            AnimatedVisibility(
                visible,
                enter = slideInVertically(tween(300, easing = IosNavEasing)) { it } + fadeIn(),
                exit = slideOutVertically { it } + fadeOut()
            ) {
                Column(
                    Modifier.navigationBarsPadding().padding(horizontal = 8.dp).padding(bottom = 8.dp)
                        .widthIn(max = 420.dp).fillMaxWidth()
                ) {
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(13.dp)).background(c.alertBg)) {
                        if (!title.isNullOrBlank()) {
                            Text(
                                title, fontSize = 13.sp, color = c.secondary, textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)
                            )
                            Box(Modifier.fillMaxWidth().height(0.33.dp).background(c.alertSeparator))
                        }
                        actions.filter { it.role != IosButtonRole.Cancel }.forEachIndexed { i, a ->
                            if (i > 0) Box(Modifier.fillMaxWidth().height(0.33.dp).background(c.alertSeparator))
                            Box(
                                Modifier.fillMaxWidth().height(57.dp).iosHighlight { onDismiss(); a.onClick() },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(a.label, fontSize = 20.sp,
                                    color = if (a.role == IosButtonRole.Destructive) c.systemRed else c.systemBlue)
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    val cancel = actions.firstOrNull { it.role == IosButtonRole.Cancel }
                        ?: IosAlertButton("取消", IosButtonRole.Cancel) { }
                    Box(
                        Modifier.fillMaxWidth().height(57.dp).clip(RoundedCornerShape(13.dp))
                            .background(c.card).iosHighlight { onDismiss(); cancel.onClick() },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(cancel.label, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = c.systemBlue)
                    }
                }
            }
        }
    }
}

// ------------------------------------------------------------ segmented control

/**
 * Bark HomeExampleSegmentedControl: text segments with a sliding selection
 * pill animated over 0.18s.
 */
@Composable
fun IosSegmented(options: List<String>, selected: String, onSelect: (String) -> Unit) {
    val c = LocalBark.current
    val density = LocalDensity.current
    val widths = remember(options) { mutableStateListOf<Float>().apply { repeat(options.size) { add(0f) } } }
    val index = options.indexOf(selected).coerceAtLeast(0)
    val x by animateDpAsState(
        with(density) { widths.take(index).sum().toDp() }, tween(180), label = "segX"
    )
    val w by animateDpAsState(with(density) { widths.getOrElse(index) { 0f }.toDp() }, tween(180), label = "segW")
    Box(Modifier.clip(RoundedCornerShape(8.dp))) {
        Box(
            Modifier.offset(x = x).width(w).height(22.dp).clip(RoundedCornerShape(6.dp)).background(c.card)
        )
        Row {
            options.forEachIndexed { i, o ->
                Box(
                    Modifier.height(22.dp).onSizeChanged { widths[i] = it.width.toFloat() }
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() }, indication = null
                        ) { onSelect(o) }
                        .padding(horizontal = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        o, fontSize = 11.sp, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                        fontWeight = if (o == selected) FontWeight.Bold else FontWeight.Normal,
                        color = if (o == selected) c.text else c.greyBase
                    )
                }
            }
        }
    }
}
