package com.wright.bark

import android.content.Intent
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import kotlin.concurrent.thread
import java.util.Date
import java.util.Locale

// MIT License — Copyright (c) 2018 Feng (Finb/Bark).

fun relativeTime(t: Long): String {
    val diff = System.currentTimeMillis() - t
    return when {
        diff < 60_000 -> "刚刚"
        diff < 3_600_000 -> "${diff / 60_000} 分钟前"
        diff < 86_400_000 -> "${diff / 3_600_000} 小时前"
        diff < 7 * 86_400_000 -> "${diff / 86_400_000} 天前"
        else -> SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(t))
    }
}

fun exactTime(t: Long): String =
    SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date(t))

/** iOS MessageDeleteTimeRange: lastHour / today / todayAndYesterday / lastMonth / allTime / beforeToday. */
fun clearRanges(now: Long = System.currentTimeMillis()): List<Pair<String, LongRange>> {
    val cal = java.util.Calendar.getInstance().apply {
        timeInMillis = now
        set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0)
        set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
    }
    val today = cal.timeInMillis
    val yesterday = today - 86_400_000L
    val end = Long.MAX_VALUE - 1
    return listOf(
        "最近一小时" to (now - 3_600_000L)..end,
        "今天" to today..end,
        "昨天和今天" to yesterday..end,
        "最近一个月" to (now - 30L * 86_400_000L)..end,
        "今天之前" to 0L..today,
        "昨天之前" to 0L..yesterday,
        "所有时间" to 0L..end
    )
}

// ---------------------------------------------------------------- history

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun HistoryPage(
    scrollSignal: Int = 0,
    previewItems: List<MessageItem>? = null,
    previewExpanded: Set<String> = emptySet()
) {
    val c = LocalBark.current
    val ctx = LocalContext.current
    var items by remember { mutableStateOf(previewItems ?: HistoryStore.list(ctx)) }
    var query by remember { mutableStateOf("") }
    var groupFilter by remember { mutableStateOf<String?>(null) }
    var expandedGroups by remember { mutableStateOf(previewExpanded) }
    var confirmClearAll by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    LaunchedEffect(scrollSignal) {
        if (scrollSignal > 0 && items.isNotEmpty()) listState.animateScrollToItem(0)
    }

    fun reload() { if (previewItems == null) items = HistoryStore.list(ctx) }

    val filtered = items.filter {
        (groupFilter == null || it.group == groupFilter) &&
            (query.isEmpty() || (it.title + it.subtitle + it.body + it.group).contains(query, true))
    }
    // iOS GroupPinSettingManager: pinning is per group; pinned groups go first.
    val prefsH = remember { HistoryStore.prefs(ctx) }
    var pinnedGroups by remember {
        mutableStateOf(prefsH.getStringSet("pinned_groups", emptySet())?.toSet() ?: emptySet())
    }
    fun togglePin(g: String) {
        pinnedGroups = if (g in pinnedGroups) pinnedGroups - g else pinnedGroups + g
        prefsH.edit().putStringSet("pinned_groups", pinnedGroups).apply()
    }
    val groups = filtered.groupBy { it.group }.entries
        .sortedByDescending { it.key in pinnedGroups }
        .associate { it.key to it.value }
    val allGroupNames = items.map { it.group }.distinct()
    val searching = query.isNotEmpty()

    var clearRange by remember { mutableStateOf<Pair<String, LongRange>?>(null) }
    clearRange?.let { (label, range) ->
        IosAlert(
            onDismiss = { clearRange = null },
            title = "清除以下时间段的历史消息:", message = label,
            buttons = listOf(
                IosAlertButton("取消", IosButtonRole.Cancel) { },
                IosAlertButton("清除", IosButtonRole.Destructive) {
                    HistoryStore.deleteRange(ctx, range.first, range.last); reload()
                }
            )
        )
    }
    if (confirmClearAll) {
        IosActionSheet(
            onDismiss = { confirmClearAll = false },
            title = "清除以下时间段的历史消息:",
            actions = clearRanges().map { (label, range) ->
                IosAlertButton(label, IosButtonRole.Destructive) { clearRange = label to range }
            } + IosAlertButton("取消", IosButtonRole.Cancel) { }
        )
    }

    val anyCollapsed = groups.entries.any { it.value.size > 1 && it.key !in expandedGroups }
    val header: @Composable () -> Unit = {
        Column(Modifier.fillMaxWidth()) {
            IosNavBarSpacer()
            IosLargeTitle("历史消息")
            Spacer(Modifier.height(4.dp))
            // UISearchBar: grey fill, magnifier + placeholder, radius 10.
            Row(
                Modifier.fillMaxWidth().height(36.dp)
                    .clip(RoundedCornerShape(10.dp)).background(c.codePanel)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ResIcon(R.drawable.ic_search, null, Modifier.size(17.dp), c.greyBase)
                Spacer(Modifier.width(6.dp))
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty())
                        Text("搜索", fontSize = 17.sp, color = c.greyBase)
                    BasicTextField(
                        query, { query = it }, singleLine = true,
                        textStyle = androidx.compose.ui.text.TextStyle(fontSize = 17.sp, color = c.text),
                        cursorBrush = SolidColor(c.blueDarken1),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (query.isNotEmpty()) {
                    Box(
                        Modifier.size(18.dp).clip(CircleShape).background(c.greyBase)
                            .pressClickable { query = "" },
                        contentAlignment = Alignment.Center
                    ) { ResIcon(R.drawable.ic_close, "清除搜索", Modifier.size(11.dp), Color.White) }
                }
            }
            if (previewItems == null && allGroupNames.size > 1) {
                Spacer(Modifier.height(10.dp))
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    GroupChip("全部", groupFilter == null) { groupFilter = null }
                    allGroupNames.forEach { g ->
                        GroupChip(g.ifBlank { "默认分组" }, groupFilter == g) { groupFilter = g }
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
        }
    }

    val titleH = with(LocalDensity.current) { IosLargeTitleHeight.toPx() }
    val scrolled = if (filtered.isEmpty()) 0f
        else if (listState.firstVisibleItemIndex > 0) titleH * 2 else listState.firstVisibleItemScrollOffset.toFloat()

    Box(Modifier.fillMaxSize()) {
        if (filtered.isEmpty()) {
            Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
                header()
                Column(
                    Modifier.fillMaxWidth().weight(1f).padding(bottom = 96.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Box(
                        Modifier.size(72.dp).clip(CircleShape).background(c.codePanel),
                        contentAlignment = Alignment.Center
                    ) { ResIcon(R.drawable.ic_history, null, Modifier.size(32.dp), c.greyBase) }
                    Spacer(Modifier.height(16.dp))
                    Text(
                        if (items.isEmpty()) "暂无历史消息" else "没有匹配的消息",
                        fontSize = 17.sp, fontWeight = FontWeight.Medium, color = c.text
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        if (items.isEmpty()) "收到的推送会保存在这里" else "换个关键词试试",
                        fontSize = 13.sp, fontWeight = FontWeight.Normal, color = c.secondary
                    )
                }
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize().iosBounce(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
                // iOS MessageTableViewCell: 18 between cells.
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                item(key = "header") { header() }
                if (searching) {
                    items(filtered, key = { it.id }) { item ->
                        Box(Modifier.animateItem()) {
                            SwipeMessage(item.copy(pinned = item.group in pinnedGroups),
                                onPin = { togglePin(item.group) },
                                onDelete = { HistoryStore.delete(ctx, item.id); reload() })
                        }
                    }
                } else {
                    groups.forEach { (group, groupItems) ->
                        item(key = "group-$group") {
                            Box(Modifier.animateItem()) {
                                val pinned = group in pinnedGroups
                                GroupSection(
                                    group = group,
                                    groupItems = groupItems.map { it.copy(pinned = pinned) },
                                    expanded = group in expandedGroups || groupItems.size == 1,
                                    onToggle = {
                                        expandedGroups = if (group in expandedGroups)
                                            expandedGroups - group else expandedGroups + group
                                    },
                                    onClearGroup = { HistoryStore.deleteGroup(ctx, group); reload() },
                                    onPin = { togglePin(group) },
                                    onDelete = { item -> HistoryStore.delete(ctx, item.id); reload() },
                                    onViewAll = {
                                        groupFilter = group
                                        expandedGroups = expandedGroups + group
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
        IosNavBar(
            "历史消息", collapseFraction(scrolled),
            trailing = {
                if (items.isNotEmpty()) {
                    Box(
                        Modifier.size(36.dp).clip(CircleShape).background(c.card)
                            .border(0.5.dp, c.border, CircleShape)
                            .pressClickable {
                                expandedGroups = if (anyCollapsed) groups.keys.toSet() else emptySet()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        ResIcon(
                            if (anyCollapsed) R.drawable.ic_group_expand else R.drawable.ic_group_collapse,
                            if (anyCollapsed) "展开全部分组" else "收起全部分组",
                            Modifier.size(19.dp), c.text
                        )
                    }
                    Box(
                        Modifier.size(36.dp).clip(CircleShape).background(c.card)
                            .border(0.5.dp, c.border, CircleShape)
                            .pressClickable { confirmClearAll = true },
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            painterResource(R.drawable.ic_delete), "清除",
                            Modifier.size(19.dp), colorFilter = ColorFilter.tint(c.text)
                        )
                    }
                }
            }
        )
    }
}

@Composable
fun GroupChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val c = LocalBark.current
    Box(
        Modifier.height(28.dp).clip(RoundedCornerShape(14.dp))
            .background(if (selected) c.tabSelectedBg else c.greyLighten5)
            .border(0.5.dp, c.border, RoundedCornerShape(14.dp))
            .pressClickable(pressedAlpha = 0.64f) { onClick() }
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label, fontSize = 12.sp, fontWeight = FontWeight.Normal,
            color = if (selected) c.text else c.greyDarken3
        )
    }
}

@Composable
fun Capsule(
    text: String,
    icon: Int? = null,
    textColor: Color? = null,
    iconFirst: Boolean = false,
    onClick: () -> Unit
) {
    val c = LocalBark.current
    Row(
        Modifier.height(28.dp).clip(RoundedCornerShape(14.dp)).background(c.greyLighten5)
            .border(0.5.dp, c.dividerLight, RoundedCornerShape(14.dp))
            .pressClickable(pressedAlpha = 0.64f) { onClick() }
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null && iconFirst) {
            ResIcon(icon, null, Modifier.size(14.dp), c.greyDarken2)
            Spacer(Modifier.width(2.dp))
        }
        Text(text, fontSize = 12.sp, fontWeight = FontWeight.Normal, color = textColor ?: c.greyDarken3)
        if (icon != null && !iconFirst) {
            Spacer(Modifier.width(2.dp))
            ResIcon(icon, null, Modifier.size(14.dp), c.greyDarken2)
        }
    }
}

@Composable
fun GroupSection(
    group: String,
    groupItems: List<MessageItem>,
    expanded: Boolean,
    onToggle: () -> Unit,
    onClearGroup: () -> Unit,
    onPin: (MessageItem) -> Unit,
    onDelete: (MessageItem) -> Unit,
    onViewAll: () -> Unit = {}
) {
    val c = LocalBark.current
    var confirmClear by remember(group) { mutableStateOf(false) }
    // Single-message groups render as a plain card (no group header).
    if (groupItems.size == 1) {
        SwipeMessage(
            groupItems[0], showGroupTag = true,
            onPin = { onPin(groupItems[0]) }, onDelete = { onDelete(groupItems[0]) }
        )
        return
    }
    LaunchedEffect(confirmClear) {
        if (confirmClear) { kotlinx.coroutines.delay(3000); confirmClear = false }
    }
    // iOS expands/collapses a group with a 0.6s spring, damping 0.8.
    Column(Modifier.fillMaxWidth().animateContentSize(spring(dampingRatio = 0.8f, stiffness = 110f))) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (groupItems.firstOrNull()?.pinned == true) {
                ResIcon(R.drawable.ic_pin, "已置顶", Modifier.size(14.dp), c.blue)
                Spacer(Modifier.width(4.dp))
            }
            Text(
                group.ifBlank { "默认分组" }, fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold, color = c.text
            )
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier.height(20.dp).clip(RoundedCornerShape(10.dp)).background(c.greyLighten5)
                    .border(0.5.dp, c.dividerLight, RoundedCornerShape(10.dp))
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "${groupItems.size}", fontSize = 11.sp,
                    fontWeight = FontWeight.Medium, color = c.greyDarken2
                )
            }
            Spacer(Modifier.weight(1f))
            if (groupItems.size > 1) {
                if (expanded) Capsule("收起", R.drawable.ic_expand_more, iconFirst = true) { onToggle() }
                else Capsule("查看全部 ${groupItems.size} 条", R.drawable.ic_chevron_right) { onToggle() }
                Spacer(Modifier.width(8.dp))
            }
            // ShowLessAndClearView: × expands into「清除」over 0.3s, second tap clears.
            Box(
                Modifier.height(28.dp).clip(RoundedCornerShape(14.dp))
                    .background(if (confirmClear) c.systemRed else c.greyLighten5)
                    .animateContentSize(tween(300))
                    .pressClickable(pressedAlpha = 0.64f) {
                        if (confirmClear) { confirmClear = false; onClearGroup() } else confirmClear = true
                    }
                    .padding(horizontal = if (confirmClear) 12.dp else 7.dp),
                contentAlignment = Alignment.Center
            ) {
                if (confirmClear) Text("清除", fontSize = 12.sp, color = Color.White)
                else ResIcon(R.drawable.ic_close, "清除该组", Modifier.size(14.dp), c.greyDarken2)
            }
        }
        Spacer(Modifier.height(8.dp))
        if (expanded) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                groupItems.forEach { item ->
                    SwipeMessage(item, onPin = { onPin(item) }, onDelete = { onDelete(item) })
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                    Capsule("查看全部 ${groupItems.size} 条", R.drawable.ic_chevron_right) { onViewAll() }
                }
            }
        } else {
            // Collapsed like iOS: top card + at most 1 card peeking 8dp behind,
            // scaleX 1 - 0.04 * index.
            val stack = minOf(1, groupItems.size - 1)
            val density = LocalDensity.current
            Box(Modifier.padding(bottom = (stack * 8).dp)) {
                for (idx in stack downTo 1) {
                    Box(
                        Modifier.graphicsLayer {
                            translationY = with(density) { (idx * 8).dp.toPx() }
                            scaleX = 1f - idx * 0.04f
                        }
                    ) {
                        MessageCard(groupItems[0], ghost = true, overlayAlpha = if (idx == 1) 0.02f else 0.03f)
                    }
                }
                val top = groupItems[0]
                SwipeMessage(top, onPin = { onPin(top) }, onDelete = { onDelete(top) })
            }
        }
    }
}

@Composable
fun SwipeMessage(item: MessageItem, showGroupTag: Boolean = false, onPin: () -> Unit, onDelete: () -> Unit) {
    val c = LocalBark.current
    // UITableView trailing swipe: 删除 (destructive) then 置顶 (blue), as in iOS.
    IosSwipeRow(
        listOf(
            IosSwipeAction("删除", c.systemRed, onDelete),
            IosSwipeAction(if (item.pinned) "取消置顶" else "置顶", c.blue, onPin)
        )
    ) {
        MessageCard(item, showGroupTag = showGroupTag, onPin = onPin, onDelete = onDelete)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MessageCard(
    item: MessageItem,
    showGroupTag: Boolean = false,
    ghost: Boolean = false,
    overlayAlpha: Float = 0f,
    onPin: () -> Unit = {},
    onDelete: () -> Unit = {}
) {
    val c = LocalBark.current
    val ctx = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    // UIContextMenu lift: the card scales up slightly while its menu is open.
    val lift by androidx.compose.animation.core.animateFloatAsState(
        if (menu) 1.03f else 1f, spring(dampingRatio = 0.7f, stiffness = 500f), label = "lift"
    )
    Box(
        // iOS MessageItemView panel: radius 10, no border, no shadow.
        Modifier.fillMaxWidth().graphicsLayer { scaleX = lift; scaleY = lift }
            .clip(RoundedCornerShape(10.dp)).background(c.card)
    ) {
        Column(
            Modifier.fillMaxWidth()
                .then(
                    if (ghost) Modifier.graphicsLayer { alpha = 0f }
                    else Modifier.combinedClickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { if (item.url.isNotBlank()) openUrl(ctx, item.url) },
                        onLongClick = {
                            haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                            menu = true
                        }
                    )
                )
                .padding(start = 12.dp, end = 12.dp, top = 16.dp, bottom = 12.dp)
        ) {
            if (item.title.isNotBlank()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        item.title, fontSize = 16.sp, fontWeight = FontWeight.Medium,
                        color = c.text, modifier = Modifier.weight(1f)
                    )
                    if (false && showGroupTag && item.group.isNotBlank()) {
                        Box(
                            Modifier.height(20.dp).clip(RoundedCornerShape(10.dp))
                                .background(c.accentBlue).padding(horizontal = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                item.group, fontSize = 11.sp,
                                fontWeight = FontWeight.Medium, color = c.blueDarken1
                            )
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
            }
            if (item.subtitle.isNotBlank()) {
                Text(item.subtitle, fontSize = 16.sp, fontWeight = FontWeight.Medium, color = c.text)
                Spacer(Modifier.height(6.dp))
            }
            if (item.body.isNotBlank()) {
                if (item.type == "markdown")
                    Text(markdownAnnotated(item.body), fontSize = 14.sp, fontWeight = FontWeight.Normal, color = c.text)
                else
                    Text(item.body, fontSize = 14.sp, fontWeight = FontWeight.Normal, color = c.text)
            }
            if (item.url.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    item.url, fontSize = 14.sp, fontWeight = FontWeight.Normal,
                    color = c.text
                )
            }
            if (item.image.isNotBlank() && !ghost) {
                Spacer(Modifier.height(8.dp))
                // iOS: placeholder 200x100, width <= 500, height <= 400, radius 4.
                coil.compose.SubcomposeAsyncImage(
                    model = item.image, contentDescription = null,
                    modifier = Modifier.widthIn(max = 500.dp).heightIn(max = 400.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .clickable { openUrl(ctx, item.image) },
                    contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                    loading = { Box(Modifier.size(200.dp, 100.dp).background(c.codePanel)) },
                    error = { Box(Modifier.size(200.dp, 100.dp).background(c.codePanel)) }
                )
            }
            Spacer(Modifier.height(12.dp))
            // Tap toggles relative / exact time (iOS MessageItemView dateLabel).
            var exact by remember(item.id) { mutableStateOf(false) }
            Text(
                if (exact) exactTime(item.time) else relativeTime(item.time),
                fontSize = 11.sp, fontWeight = FontWeight.Medium, color = c.greyBase,
                modifier = Modifier.clickable(
                    interactionSource = remember { MutableInteractionSource() }, indication = null
                ) { exact = !exact }
            )
            if (!ghost) {
                DropdownMenu(
                    menu, { menu = false },
                    shape = RoundedCornerShape(13.dp), containerColor = c.alertBg,
                    shadowElevation = 12.dp
                ) {
                    DropdownMenuItem(
                        text = { Text("复制", fontSize = 17.sp, color = c.text) },
                        onClick = {
                            menu = false
                            copyText(ctx, "message", listOf(item.title, item.subtitle, item.body)
                                .filter { it.isNotBlank() }.joinToString("\n"))
                        })
                    DropdownMenuItem(
                        text = { Text(if (item.pinned) "取消置顶" else "置顶", fontSize = 17.sp, color = c.text) },
                        onClick = { menu = false; onPin() })
                    DropdownMenuItem(
                        text = { Text("删除", fontSize = 17.sp, color = c.systemRed) },
                        onClick = { menu = false; onDelete() })
                }
            }
        }
        if (overlayAlpha > 0f) {
            Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = overlayAlpha)))
        }
    }
}

/** Basic Markdown rendering for history cards: headings, bold, italic, code, links, lists. */
fun markdownAnnotated(md: String): AnnotatedString = buildAnnotatedString {
    val lines = md.lines()
    lines.forEachIndexed { idx, raw ->
        var line = raw
        var heading = false
        when {
            line.startsWith("### ") -> { line = line.drop(4); heading = true }
            line.startsWith("## ") -> { line = line.drop(3); heading = true }
            line.startsWith("# ") -> { line = line.drop(2); heading = true }
            line.startsWith("- ") || line.startsWith("* ") -> line = "• " + line.drop(2)
        }
        val render: () -> Unit = {
            var i = 0
            while (i < line.length) {
                when {
                    line.startsWith("**", i) -> {
                        val end = line.indexOf("**", i + 2)
                        if (end > i) {
                            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                                append(line.substring(i + 2, end))
                            }
                            i = end + 2
                        } else { append(line[i]); i++ }
                    }
                    line[i] == '`' -> {
                        val end = line.indexOf('`', i + 1)
                        if (end > i) {
                            withStyle(SpanStyle(fontFamily = FontFamily.Monospace)) {
                                append(line.substring(i + 1, end))
                            }
                            i = end + 1
                        } else { append(line[i]); i++ }
                    }
                    line[i] == '[' -> {
                        val close = line.indexOf("](", i)
                        val end = if (close > i) line.indexOf(')', close + 2) else -1
                        if (close > i && end > close) {
                            append(line.substring(i + 1, close))
                            i = end + 1
                        } else { append(line[i]); i++ }
                    }
                    line[i] == '*' || line[i] == '_' -> {
                        val end = line.indexOf(line[i], i + 1)
                        if (end > i + 1) {
                            withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                                append(line.substring(i + 1, end))
                            }
                            i = end + 1
                        } else { append(line[i]); i++ }
                    }
                    else -> { append(line[i]); i++ }
                }
            }
        }
        if (heading) withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { render() } else render()
        if (idx < lines.lastIndex) append("\n")
    }
}

// ---------------------------------------------------------------- settings

@Composable
fun SettingsPage(
    token: String,
    tokenError: String,
    fetching: Boolean,
    retry: () -> Unit,
    scrollSignal: Int = 0,
    // Screenshot-preview sample values; null = real values in the app.
    previewCount: Int? = null,
    previewTokenDisplay: String? = null,
    previewRunId: String? = null,
    previewArchive: Boolean? = null
) {
    val c = LocalBark.current
    val ctx = LocalContext.current
    val prefs = remember { HistoryStore.prefs(ctx) }
    var count by remember { mutableStateOf(previewCount ?: HistoryStore.list(ctx).size) }
    var archiveByDefault by remember {
        mutableStateOf(previewArchive ?: prefs.getBoolean("archive_by_default", true))
    }
    var showImportExport by remember { mutableStateOf(false) }
    val scrollState = rememberScrollState()
    LaunchedEffect(scrollSignal) { if (scrollSignal > 0) scrollState.animateScrollTo(0) }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            try {
                ctx.contentResolver.openOutputStream(uri)?.use {
                    it.write(HistoryStore.exportJson(ctx).toByteArray())
                }
                Toast.makeText(ctx, "已导出 $count 条消息", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(ctx, "导出失败：${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            try {
                val text = ctx.contentResolver.openInputStream(uri)
                    ?.bufferedReader()?.readText() ?: ""
                val n = HistoryStore.importJson(ctx, text)
                count = HistoryStore.list(ctx).size
                Toast.makeText(ctx, "已导入 $n 条消息", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(ctx, "导入失败：${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    if (showImportExport) {
        IosAlert(
            onDismiss = { showImportExport = false },
            title = "导入 / 导出",
            message = "将 $count 条历史消息导出为 JSON 文件，或从 JSON 文件导入（追加，不覆盖现有消息）。",
            buttons = listOf(
                IosAlertButton("导出") { exportLauncher.launch("bark-history.json") },
                IosAlertButton("导入") { importLauncher.launch(arrayOf("application/json", "text/plain")) },
                IosAlertButton("取消", IosButtonRole.Cancel) { }
            )
        )
    }

    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().iosBounce().verticalScroll(scrollState)
                .padding(horizontal = 16.dp).padding(bottom = 96.dp)
        ) {
            IosNavBarSpacer()
            IosLargeTitle("设置")
            Spacer(Modifier.height(8.dp))

            SectionHeader("历史消息")
            SettingsGroup {
                Row(
                    Modifier.fillMaxWidth().height(44.dp)
                        .pressClickable(pressedAlpha = 0.64f) { showImportExport = true }
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "导入 / 导出", fontSize = 17.sp, fontWeight = FontWeight.Normal,
                        color = c.blueDarken1, modifier = Modifier.weight(1f)
                    )
                    Text("$count 条消息", fontSize = 15.sp, fontWeight = FontWeight.Normal, color = c.secondary)
                    ResIcon(R.drawable.ic_chevron_right, null, Modifier.size(16.dp), c.greyBase)
                }
                GroupDivider()
                Row(
                    Modifier.fillMaxWidth().height(44.dp).padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "默认保存", fontSize = 17.sp, fontWeight = FontWeight.Normal,
                        color = c.text, modifier = Modifier.weight(1f)
                    )
                    IosSwitch(archiveByDefault) {
                        archiveByDefault = it
                        prefs.edit().putBoolean("archive_by_default", it).apply()
                    }
                }
                Text(
                    "当推送请求URL没有指定 isArchive 参数时，将按照此设置来决定是否保存通知消息",
                    fontSize = 12.sp, fontWeight = FontWeight.Normal, color = c.secondary,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp)
                )
            }

            SectionHeader("通知")
            SettingsGroup {
                val nm = remember { ctx.getSystemService(android.app.NotificationManager::class.java) }
                var dndGranted by remember { mutableStateOf(nm?.isNotificationPolicyAccessGranted == true) }
                // Refresh after returning from the system settings page.
                @Suppress("DEPRECATION")
                val lifecycleOwner = androidx.compose.ui.platform.LocalLifecycleOwner.current
                androidx.compose.runtime.DisposableEffect(lifecycleOwner) {
                    val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
                        if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME)
                            dndGranted = nm?.isNotificationPolicyAccessGranted == true
                    }
                    lifecycleOwner.lifecycle.addObserver(obs)
                    onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
                }
                SettingRow("勿扰模式权限", if (dndGranted) "已授权" else "未授权") {
                    ctx.startActivity(
                        Intent(android.provider.Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                }
                Text(
                    "level=critical / timeSensitive 的推送需要此权限才能在勿扰模式下响铃（对应 iOS 重要警告）。",
                    fontSize = 12.sp, fontWeight = FontWeight.Normal, color = c.secondary,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp)
                )
            }

            SectionHeader("信息")
            SettingsGroup {
                SettingRow(
                    "Device Token",
                    previewTokenDisplay ?: if (token.isEmpty()) "未获取" else maskToken(token)
                ) { if (token.isNotEmpty()) copyText(ctx, "token", token) else retry() }
                GroupDivider()
                if (tokenError.isNotEmpty()) {
                    Text(
                        tokenError, fontSize = 13.sp, color = Color(0xFFCF222E),
                        modifier = Modifier.pressClickable { retry() }
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                    )
                    GroupDivider()
                } else if (fetching && token.isEmpty()) {
                    Text(
                        "正在获取 FCM Token…", fontSize = 13.sp, color = c.secondary,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                    )
                    GroupDivider()
                }
                SettingRow("GitHub Run ID", previewRunId ?: BuildConfig.GITHUB_RUN_ID, valueColor = c.greyDarken2) {
                    val id = BuildConfig.GITHUB_RUN_ID
                    openUrl(
                        ctx,
                        if (id.all { it.isDigit() })
                            "https://github.com/zhuzihao130619-tech/bark-android/actions/runs/$id"
                        else "https://github.com/zhuzihao130619-tech/bark-android/actions"
                    )
                }
                Text(
                    "当前 APK 的 GitHub Actions 构建编号，点击打开对应构建页。本地构建显示 local。",
                    fontSize = 12.sp, fontWeight = FontWeight.Normal, color = c.secondary,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp)
                )
            }

            if (previewCount == null) {
            SectionHeader("说明")
            SettingsGroup {
                Text(
                    "官方 api.day.app 仅支持 APNs，实际收 FCM 推送需配合支持 FCM 的自建服务端。",
                    fontSize = 13.sp, fontWeight = FontWeight.Normal, color = c.secondary,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                )
            }

            }
            SectionHeader("其他")
            SettingsGroup {
                SettingRow("常见问题", "") { openUrl(ctx, "https://github.com/Finb/Bark") }
                GroupDivider()
                SettingRow("使用文档", "") { openUrl(ctx, "https://bark.day.app/#/tutorial") }
                GroupDivider()
                SettingRow("开源代码", "") {
                    openUrl(ctx, "https://github.com/zhuzihao130619-tech/bark-android")
                }
            }
            if (previewCount == null) {
            Spacer(Modifier.height(24.dp))
            Text(
                "Bark Android ${BuildConfig.VERSION_NAME}\n" +
                    "UI 复刻自 Finb/Bark（MIT License）\nCopyright (c) 2018 Feng",
                fontSize = 12.sp, fontWeight = FontWeight.Normal, color = c.secondary,
                lineHeight = 18.sp, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center
            )
            }
        }
        IosNavBar("设置", collapseFraction(scrollState.value.toFloat()))
    }
}

@Composable
fun SectionHeader(text: String) {
    val c = LocalBark.current
    Text(
        text, fontSize = 12.sp, fontWeight = FontWeight.Normal, color = c.secondary,
        modifier = Modifier.padding(start = 13.dp, end = 13.dp, top = 12.dp, bottom = 12.dp)
    )
}

@Composable
fun SettingsGroup(content: @Composable ColumnScope.() -> Unit) {
    val c = LocalBark.current
    Column(
        // iOS insetGrouped: no border around the group.
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(c.card),
        content = content
    )
}

@Composable
fun GroupDivider() {
    val c = LocalBark.current
    Box(Modifier.padding(start = 16.dp).fillMaxWidth().height(0.5.dp).background(c.dividerLight))
}

@Composable
fun SettingRow(
    label: String,
    value: String,
    valueColor: Color? = null,
    onClick: (() -> Unit)? = null
) {
    val c = LocalBark.current
    Row(
        Modifier.fillMaxWidth().height(44.dp)
            .then(if (onClick != null) Modifier.iosHighlight { onClick() } else Modifier)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label, fontSize = 17.sp, fontWeight = FontWeight.Normal,
            color = c.text, modifier = Modifier.weight(1f)
        )
        if (value.isNotEmpty())
            Text(value, fontSize = 17.sp, fontWeight = FontWeight.Normal, color = valueColor ?: c.greyDarken2)
        if (onClick != null) ResIcon(R.drawable.ic_chevron_right, null, Modifier.size(16.dp), c.greyBase)
    }
}

// ---------------------------------------------------------------- sub-pages

@Composable
fun SubPageScaffold(title: String, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val c = LocalBark.current
    val scroll = rememberScrollState()
    Box(Modifier.fillMaxSize().background(c.background)) {
        Column(
            Modifier.fillMaxSize().iosBounce().verticalScroll(scroll)
                .padding(horizontal = 16.dp).padding(bottom = 96.dp)
        ) {
            IosNavBarSpacer()
            IosLargeTitle(title)
            Spacer(Modifier.height(8.dp))
            content()
        }
        IosNavBar(
            title, collapseFraction(scroll.value.toFloat()),
            leading = {
                Box(
                    Modifier.size(36.dp).clip(CircleShape).background(c.card)
                        .border(0.5.dp, c.border, CircleShape)
                        .pressClickable { onBack() },
                    contentAlignment = Alignment.Center
                ) {
                    Box(Modifier.graphicsLayer { rotationZ = 180f }) {
                        ResIcon(R.drawable.ic_chevron_right, "返回", Modifier.size(18.dp), c.text)
                    }
                }
            }
        )
    }
}

@Composable
fun ServersPage(
    servers: List<BarkServer>,
    currentId: String,
    onServersChange: (List<BarkServer>, String) -> Unit,
    onRegister: (BarkServer, String, (String?) -> Unit) -> Unit,
    onBack: () -> Unit
) {
    val c = LocalBark.current
    val ctx = LocalContext.current
    var input by remember { mutableStateOf("") }
    // iOS ServerListViewController: online/offline state from GET /ping.
    var online by remember { mutableStateOf<Map<String, Boolean>>(emptyMap()) }
    LaunchedEffect(servers.map { it.base }) {
        servers.forEach { s ->
            thread {
                val ok = ServerStore.ping(s)
                android.os.Handler(android.os.Looper.getMainLooper()).post { online = online + (s.id to ok) }
            }
        }
    }
    var actionFor by remember { mutableStateOf<BarkServer?>(null) }
    var resetFor by remember { mutableStateOf<BarkServer?>(null) }
    var renameFor by remember { mutableStateOf<BarkServer?>(null) }
    var deleteFor by remember { mutableStateOf<BarkServer?>(null) }
    var dialogInput by remember { mutableStateOf("") }

    resetFor?.let { srv ->
        IosInputDialog(
            title = "重置或还原Key", message = "重置直接点确定，还原请先输入旧的Key",
            value = dialogInput, placeholder = "不输入或输入旧的Key",
            onValueChange = { dialogInput = it },
            onDismiss = { resetFor = null },
            onConfirm = {
                val k = dialogInput.trim(); resetFor = null
                onRegister(srv, k) { err ->
                    Toast.makeText(ctx, err ?: "Key 已更新", Toast.LENGTH_SHORT).show()
                }
            }
        )
    }
    renameFor?.let { srv ->
        IosInputDialog(
            title = "设置服务器名称", message = null,
            value = dialogInput, placeholder = srv.host,
            onValueChange = { dialogInput = it },
            onDismiss = { renameFor = null },
            onConfirm = {
                val n = dialogInput.trim().ifBlank { null }; renameFor = null
                onServersChange(servers.map { if (it.id == srv.id) it.copy(name = n) else it }, currentId)
            }
        )
    }
    deleteFor?.let { srv ->
        IosAlert(
            onDismiss = { deleteFor = null }, title = "确定删除服务器吗？", message = srv.host,
            buttons = listOf(
                IosAlertButton("取消", IosButtonRole.Cancel) { },
                IosAlertButton("删除服务器", IosButtonRole.Destructive) {
                    onServersChange(servers.filter { it.id != srv.id }, currentId)
                }
            )
        )
    }

    actionFor?.let { server ->
        IosActionSheet(
            onDismiss = { actionFor = null },
            title = server.addressWithKey,
            actions = listOfNotNull(
                IosAlertButton("复制地址和Key") { copyText(ctx, "server", server.addressWithKey) },
                IosAlertButton("重置或还原Key") { dialogInput = ""; resetFor = server },
                IosAlertButton("设为预览服务器") {
                    onServersChange(servers, server.id)
                    if (server.key.isEmpty()) onRegister(server, "") { }
                },
                IosAlertButton("设置服务器名称") { dialogInput = server.name ?: ""; renameFor = server },
                if (servers.size > 1) IosAlertButton("删除服务器", IosButtonRole.Destructive) { deleteFor = server }
                else null,
                IosAlertButton("取消", IosButtonRole.Cancel) { }
            )
        )
    }

    SubPageScaffold("服务器列表", onBack) {
        SettingsGroup {
            servers.forEachIndexed { i, server ->
                Box {
                    Row(
                        Modifier.fillMaxWidth().height(60.dp)
                            .iosHighlight { actionFor = server }
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val state = online[server.id]
                        ResIcon(
                            if (state == false) R.drawable.ic_server_offline else R.drawable.ic_server_online,
                            if (state == false) "离线" else "在线", Modifier.size(20.dp),
                            when (state) { true -> c.green; false -> Color(0xFFCF222E); null -> c.greyBase }
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(server.displayName, fontSize = 17.sp, color = c.text, maxLines = 1,
                                overflow = TextOverflow.Ellipsis)
                            Text(
                                if (server.key.isEmpty()) "${server.base}（未注册）" else server.addressWithKey,
                                fontSize = 12.sp, color = c.secondary, maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (server.id == currentId)
                            ResIcon(R.drawable.ic_check, "预览服务器", Modifier.size(20.dp), c.blueDarken1)
                    }

                }
                if (i < servers.lastIndex) GroupDivider()
            }
        }
        Spacer(Modifier.height(16.dp))
        CardBox {
            Text("添加私有服务器", fontSize = 17.sp, fontWeight = FontWeight.Medium, color = c.text)
            Spacer(Modifier.height(6.dp))
            Text(
                "自建 bark-server 地址，可带 http:// 或 https://。收 FCM 推送需服务端支持 device_type=android。",
                fontSize = 13.sp, fontWeight = FontWeight.Normal, color = c.secondary
            )
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                input, { input = it }, singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("https://bark.example.com", color = c.greyBase) },
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = c.background, unfocusedContainerColor = c.background,
                    focusedBorderColor = c.border, unfocusedBorderColor = c.border,
                    focusedTextColor = c.text, unfocusedTextColor = c.text
                )
            )
            Spacer(Modifier.height(12.dp))
            Box(
                Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(18.dp))
                    .background(c.button).border(0.5.dp, c.border, RoundedCornerShape(18.dp))
                    .pressClickable(enabled = input.isNotBlank()) {
                        val host = normalizeServer(input)
                        if (host.isNotEmpty()) {
                            val existing = servers.firstOrNull { it.host == host }
                            if (existing != null) onServersChange(servers, existing.id)
                            else {
                                val srv = ServerStore.newServer(input)
                                onServersChange(servers + srv, srv.id)
                                onRegister(srv, "") { err ->
                                    Toast.makeText(ctx, err ?: "已注册到 ${srv.host}", Toast.LENGTH_SHORT).show()
                                }
                            }
                            input = ""
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Text("添加并注册", fontSize = 15.sp, fontWeight = FontWeight.Normal, color = c.text)
            }
        }
    }
}

@Composable
fun IosInputDialog(
    title: String, message: String?, value: String, placeholder: String,
    onValueChange: (String) -> Unit, onDismiss: () -> Unit, onConfirm: () -> Unit
) {
    val c = LocalBark.current
    IosAlert(
        onDismiss = onDismiss, title = title, message = message,
        buttons = listOf(
            IosAlertButton("取消", IosButtonRole.Cancel) { },
            IosAlertButton("确定") { onConfirm() }
        )
    ) {
        // UIAlertController text field: white fill, hairline border, radius 6.
        Box(
            Modifier.fillMaxWidth().height(30.dp).clip(RoundedCornerShape(6.dp)).background(c.card)
                .border(0.5.dp, c.alertSeparator, RoundedCornerShape(6.dp))
                .padding(horizontal = 6.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            if (value.isEmpty()) Text(placeholder, fontSize = 13.sp, color = c.greyBase, maxLines = 1)
            BasicTextField(
                value, onValueChange, singleLine = true,
                textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.sp, color = c.text),
                cursorBrush = SolidColor(c.systemBlue),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

/** UISwitch look: 51×31 track, 27dp thumb, systemGreen when on. */
@Composable
fun IosSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val c = LocalBark.current
    val offset by androidx.compose.animation.core.animateDpAsState(
        if (checked) 22.dp else 2.dp, label = "switchThumb"
    )
    val track by androidx.compose.animation.animateColorAsState(
        if (checked) c.switchGreen else c.dividerLight, label = "switchTrack"
    )
    Box(
        Modifier.size(51.dp, 31.dp).clip(RoundedCornerShape(15.5.dp)).background(track)
            .clickable(
                interactionSource = remember { MutableInteractionSource() }, indication = null
            ) { onCheckedChange(!checked) }
    ) {
        Box(
            Modifier.padding(start = offset, top = 2.dp).size(27.dp)
                .shadow(2.dp, CircleShape).clip(CircleShape).background(Color.White)
        )
    }
}

@Composable
fun ChoiceRow(label: String, options: List<String>, selected: String, onSelect: (String) -> Unit) {
    val c = LocalBark.current
    Row(
        Modifier.fillMaxWidth().height(44.dp).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, fontSize = 17.sp, color = c.text, modifier = Modifier.weight(1f))
        Row(
            Modifier.clip(RoundedCornerShape(8.dp)).background(c.codePanel).padding(2.dp)
        ) {
            options.forEach { o ->
                Box(
                    Modifier.clip(RoundedCornerShape(7.dp))
                        .background(if (o == selected) c.card else Color.Transparent)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() }, indication = null
                        ) { onSelect(o) }
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(o, fontSize = 13.sp,
                        fontWeight = if (o == selected) FontWeight.SemiBold else FontWeight.Normal,
                        color = c.text)
                }
            }
        }
    }
}

@Composable
fun EncryptionPage(onBack: () -> Unit) {
    val c = LocalBark.current
    val ctx = LocalContext.current
    val prefs = remember { HistoryStore.prefs(ctx) }
    var enabled by remember { mutableStateOf(prefs.getBoolean("enc_enabled", false)) }
    var algorithm by remember { mutableStateOf(prefs.getString("enc_algorithm", "AES128") ?: "AES128") }
    var mode by remember { mutableStateOf(prefs.getString("enc_mode", "CBC") ?: "CBC") }
    var padding by remember { mutableStateOf(prefs.getString("enc_padding", "pkcs7") ?: "pkcs7") }
    var key by remember { mutableStateOf(prefs.getString("enc_key", "") ?: "") }
    var iv by remember { mutableStateOf(prefs.getString("enc_iv", "") ?: "") }
    val keyLen = encKeyLength(algorithm)
    val ivLen = encIvLength(mode)
    SubPageScaffold("加密设置", onBack) {
        SettingsGroup {
            Row(
                Modifier.fillMaxWidth().height(44.dp).padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "启用加密推送", fontSize = 17.sp, fontWeight = FontWeight.Normal,
                    color = c.text, modifier = Modifier.weight(1f)
                )
                IosSwitch(enabled) {
                    enabled = it
                    prefs.edit().putBoolean("enc_enabled", it).apply()
                }
            }
            GroupDivider()
            ChoiceRow("算法", listOf("AES128", "AES192", "AES256"), algorithm) { algorithm = it }
            GroupDivider()
            ChoiceRow("模式", listOf("CBC", "ECB", "GCM"), mode) { mode = it }
            if (mode != "GCM") {
                GroupDivider()
                ChoiceRow("Padding", listOf("pkcs7", "noPadding"), padding) { padding = it }
            }
            Text(
                "与 Bark iOS 一致：推送参数 ciphertext 为加密后的 JSON（Base64），推送里带 iv 时优先使用推送的 iv。",
                fontSize = 12.sp, fontWeight = FontWeight.Normal, color = c.secondary,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 12.dp)
            )
        }
        Spacer(Modifier.height(16.dp))
        CardBox {
            Text("Key", fontSize = 15.sp, fontWeight = FontWeight.Normal, color = c.text)
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                key, { key = it }, singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("请输入${keyLen}位Key", color = c.greyBase) },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = c.background, unfocusedContainerColor = c.background,
                    focusedBorderColor = c.border, unfocusedBorderColor = c.border,
                    focusedTextColor = c.text, unfocusedTextColor = c.text
                )
            )
            if (ivLen > 0) {
                Spacer(Modifier.height(14.dp))
                Text("IV", fontSize = 15.sp, fontWeight = FontWeight.Normal, color = c.text)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    iv, { iv = it }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("请输入${ivLen}位Iv（推送里带 iv 时可留空）", color = c.greyBase) },
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = c.background, unfocusedContainerColor = c.background,
                        focusedBorderColor = c.border, unfocusedBorderColor = c.border,
                        focusedTextColor = c.text, unfocusedTextColor = c.text
                    )
                )
            }
            Spacer(Modifier.height(14.dp))
            Box(
                Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(18.dp))
                    .background(c.button).border(0.5.dp, c.border, RoundedCornerShape(18.dp))
                    .pressClickable {
                        if (key.length != keyLen) {
                            Toast.makeText(ctx, "请输入${keyLen}位Key", Toast.LENGTH_SHORT).show()
                        } else if (ivLen > 0 && iv.isNotEmpty() && iv.length != ivLen) {
                            Toast.makeText(ctx, "请输入${ivLen}位Iv", Toast.LENGTH_SHORT).show()
                        } else {
                            prefs.edit().putString("enc_key", key)
                                .putString("enc_iv", if (ivLen > 0) iv else "")
                                .putString("enc_algorithm", algorithm)
                                .putString("enc_mode", mode)
                                .putString("enc_padding", padding).apply()
                            Toast.makeText(ctx, "已保存", Toast.LENGTH_SHORT).show()
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Text("保存", fontSize = 15.sp, fontWeight = FontWeight.Normal, color = c.text)
            }
        }
    }
}

fun encKeyLength(algorithm: String) = when (algorithm.uppercase()) {
    "AES192" -> 24; "AES256" -> 32; else -> 16
}

/** iOS AESCryptoModel.iv: CBC 16, GCM 12, ECB none. */
fun encIvLength(mode: String) = when (mode.uppercase()) {
    "CBC" -> 16; "GCM" -> 12; else -> 0
}

@Composable
fun RingtonePage(onBack: () -> Unit) {
    val c = LocalBark.current
    val ctx = LocalContext.current
    val prefs = remember { HistoryStore.prefs(ctx) }
    // ringtone_mode: default | system | silent | file ; ringtone_uri / ringtone_label for file
    var mode by remember { mutableStateOf(prefs.getString("ringtone_mode", "default") ?: "default") }
    var fileLabel by remember { mutableStateOf(prefs.getString("ringtone_label", "") ?: "") }

    fun applyMode(newMode: String, uri: Uri? = null, label: String = "") {
        mode = newMode
        prefs.edit().putString("ringtone_mode", newMode)
            .putString("ringtone_uri", uri?.toString() ?: "")
            .putString("ringtone_label", label).apply()
        fileLabel = label
        when (newMode) {
            "silent" -> ensureChannel(ctx, silent = true, recreate = true)
            "file" -> ensureChannel(ctx, soundUri = uri, recreate = true)
            "system" -> ensureChannel(
                ctx,
                soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                recreate = true
            )
            else -> ensureChannel(ctx, recreate = true)
        }
    }

    fun preview(newMode: String, uri: Uri? = null) {
        try {
            when (newMode) {
                "silent" -> {}
                "file" -> if (uri != null) {
                    val mp = MediaPlayer()
                    mp.setDataSource(ctx, uri)
                    mp.setOnCompletionListener { it.release() }
                    mp.prepare(); mp.start()
                }
                else -> {
                    val u = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                    RingtoneManager.getRingtone(ctx, u)?.play()
                }
            }
        } catch (e: Exception) {
            Toast.makeText(ctx, "试听失败：${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    val fileLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            try {
                ctx.contentResolver.takePersistableUriPermission(
                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (e: Exception) { /* some providers don't grant persistable */ }
            val label = uri.lastPathSegment ?: "自定义音频"
            applyMode("file", uri, label)
            preview("file", uri)
        }
    }

    SubPageScaffold("自定义铃声", onBack) {
        SettingsGroup {
            val options = listOf(
                "default" to "默认铃声",
                "system" to "系统通知音",
                "silent" to "静音（仅震动）"
            )
            options.forEachIndexed { i, (value, label) ->
                Row(
                    Modifier.fillMaxWidth().height(52.dp)
                        .pressClickable(pressedAlpha = 0.64f) {
                            applyMode(value); preview(value)
                        }
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        label, fontSize = 17.sp, fontWeight = FontWeight.Normal,
                        color = c.text, modifier = Modifier.weight(1f)
                    )
                    if (mode == value)
                        ResIcon(R.drawable.ic_check, "已选", Modifier.size(20.dp), c.blueDarken1)
                }
                GroupDivider()
            }
            Row(
                Modifier.fillMaxWidth().height(52.dp)
                    .pressClickable(pressedAlpha = 0.64f) {
                        fileLauncher.launch(arrayOf("audio/*"))
                    }
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("选择音频文件", fontSize = 17.sp, fontWeight = FontWeight.Normal, color = c.text)
                    if (mode == "file" && fileLabel.isNotEmpty())
                        Text(
                            fileLabel, fontSize = 12.sp, fontWeight = FontWeight.Normal,
                            color = c.secondary, maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                }
                if (mode == "file")
                    ResIcon(R.drawable.ic_check, "已选", Modifier.size(20.dp), c.blueDarken1)
                else
                    ResIcon(R.drawable.ic_chevron_right, null, Modifier.size(16.dp), c.greyBase)
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(
            "点击选项即切换并试听。切换铃声会重建通知渠道；若系统仍用旧声音，请在系统设置里检查 Bark 通知渠道。",
            fontSize = 12.sp, fontWeight = FontWeight.Normal, color = c.secondary,
            modifier = Modifier.padding(horizontal = 16.dp)
        )
    }
}

// ---------------------------------------------------------------- previews
// Real-UI previews rendered by Roborazzi screenshot tests in CI (412x893dp,
// 9:19.5). Sample data only; the app itself shows real values.

@Composable
fun BarkHistoryPreview() {
    val c = LocalBark.current
    val now = System.currentTimeMillis()
    val items = listOf(
        MessageItem(1, "服务器 CPU 告警", "", "api 节点 CPU 使用率超过 90%，持续 5 分钟，请及时检查。", "", "Monitor", "", now - 5 * 60_000, false),
        MessageItem(2, "内存使用率提醒", "", "可用内存低于 15%，建议重启占用最高的服务。", "", "Monitor", "", now - 26 * 60_000, false),
        MessageItem(3, "银行账户变动", "", "账户尾号 1234 收到一笔转账，余额变动提醒。", "", "短信转发", "", now - 2 * 3_600_000, false),
        MessageItem(4, "网关延迟告警", "", "推送网关响应延迟超过 2 秒，已自动切换备用节点。", "", "服务告警", "", now - 5 * 3_600_000, false),
        MessageItem(5, "每日备份完成", "", "备份文件大小 128 MB，校验通过。", "", "备份", "", now - 26 * 3_600_000, false)
    )
    Box(Modifier.size(412.dp, 893.dp).background(c.background)) {
        HistoryPage(previewItems = items, previewExpanded = setOf("Monitor"))
        FloatingTabBar(1, {}, Modifier.align(Alignment.BottomCenter))
    }
}

@Composable
fun BarkSettingsPreview() {
    val c = LocalBark.current
    Box(Modifier.size(412.dp, 893.dp).background(c.background)) {
        SettingsPage(
            token = "", tokenError = "", fetching = false, retry = {},
            previewCount = 225, previewTokenDisplay = "29****a36b",
            previewRunId = "11814873056", previewArchive = true
        )
        FloatingTabBar(2, {}, Modifier.align(Alignment.BottomCenter))
    }
}
