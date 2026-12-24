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
    val groups = filtered.groupBy { it.group }
    val allGroupNames = items.map { it.group }.distinct()
    val searching = query.isNotEmpty()

    if (confirmClearAll) {
        AlertDialog(
            onDismissRequest = { confirmClearAll = false },
            containerColor = c.card,
            title = { Text("清空历史消息", fontSize = 17.sp, fontWeight = FontWeight.Medium, color = c.text) },
            text = { Text("将删除全部 ${items.size} 条历史消息，无法恢复。", fontSize = 13.sp, color = c.secondary) },
            confirmButton = {
                TextButton(onClick = {
                    confirmClearAll = false; HistoryStore.clear(ctx); reload()
                }) { Text("清空", color = Color(0xFFCF222E)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearAll = false }) { Text("取消", color = c.secondary) }
            }
        )
    }

    Column(Modifier.fillMaxSize().statusBarsPadding().padding(top = 16.dp)) {
        Row(
            Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "历史消息", fontSize = 34.sp, fontWeight = FontWeight.Bold,
                color = c.text, modifier = Modifier.weight(1f)
            )
            if (items.isNotEmpty()) {
                val anyCollapsed = groups.entries.any { it.value.size > 1 && it.key !in expandedGroups }
                Box(
                    Modifier.size(40.dp).clip(CircleShape).background(c.card)
                        .border(0.5.dp, c.border, CircleShape)
                        .pressClickable {
                            expandedGroups = if (anyCollapsed) groups.keys.toSet() else emptySet()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    ResIcon(
                        if (anyCollapsed) R.drawable.ic_group_expand else R.drawable.ic_group_collapse,
                        if (anyCollapsed) "展开全部分组" else "收起全部分组",
                        Modifier.size(20.dp), c.text
                    )
                }
                Spacer(Modifier.width(10.dp))
                Box(
                    Modifier.size(40.dp).clip(CircleShape).background(c.card)
                        .border(0.5.dp, c.border, CircleShape)
                        .pressClickable { confirmClearAll = true },
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        painterResource(R.drawable.ic_delete), "清空",
                        Modifier.size(20.dp), colorFilter = ColorFilter.tint(c.text)
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        // iOS-style search field: grey fill, hairline border, magnifier + placeholder.
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(38.dp)
                .clip(RoundedCornerShape(10.dp)).background(c.codePanel)
                .border(0.5.dp, c.border, RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ResIcon(R.drawable.ic_search, null, Modifier.size(17.dp), c.greyBase)
            Spacer(Modifier.width(6.dp))
            Box(Modifier.weight(1f)) {
                if (query.isEmpty())
                    Text("搜索", fontSize = 15.sp, color = c.greyBase)
                BasicTextField(
                    query, { query = it }, singleLine = true,
                    textStyle = androidx.compose.ui.text.TextStyle(
                        fontSize = 15.sp, color = c.text
                    ),
                    cursorBrush = SolidColor(c.blueDarken1),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (query.isNotEmpty()) {
                Box(
                    Modifier.size(20.dp).clip(CircleShape).background(c.greyBase)
                        .pressClickable { query = "" },
                    contentAlignment = Alignment.Center
                ) { ResIcon(R.drawable.ic_close, "清除搜索", Modifier.size(12.dp), Color.White) }
            }
        }
        if (previewItems == null && allGroupNames.size > 1) {
            Spacer(Modifier.height(10.dp))
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                GroupChip("全部", groupFilter == null) { groupFilter = null }
                allGroupNames.forEach { g ->
                    GroupChip(g.ifBlank { "默认分组" }, groupFilter == g) { groupFilter = g }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        if (filtered.isEmpty()) {
            Column(
                Modifier.fillMaxSize().padding(bottom = 96.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Box(
                    Modifier.size(72.dp).clip(CircleShape).background(c.codePanel)
                        .border(0.5.dp, c.border, CircleShape),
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
        } else {
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (searching) {
                    items(filtered, key = { it.id }) { item ->
                        Box(Modifier.animateItem()) {
                            SwipeMessage(item,
                                onPin = { HistoryStore.setPinned(ctx, item.id, !item.pinned); reload() },
                                onDelete = { HistoryStore.delete(ctx, item.id); reload() })
                        }
                    }
                } else {
                    groups.forEach { (group, groupItems) ->
                        item(key = "group-$group") {
                            Box(Modifier.animateItem()) {
                                GroupSection(
                                    group = group,
                                    groupItems = groupItems,
                                    expanded = group in expandedGroups || groupItems.size == 1,
                                    onToggle = {
                                        expandedGroups = if (group in expandedGroups)
                                            expandedGroups - group else expandedGroups + group
                                    },
                                    onClearGroup = { HistoryStore.deleteGroup(ctx, group); reload() },
                                    onPin = { item ->
                                        HistoryStore.setPinned(ctx, item.id, !item.pinned); reload()
                                    },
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
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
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
            if (confirmClear) {
                Capsule("确认清除", textColor = Color(0xFFCF222E)) {
                    confirmClear = false; onClearGroup()
                }
                Spacer(Modifier.width(8.dp))
                Capsule("取消") { confirmClear = false }
            } else {
                if (groupItems.size > 1) {
                    if (expanded) Capsule("收起", R.drawable.ic_expand_more, iconFirst = true) { onToggle() }
                    else Capsule("查看全部 ${groupItems.size} 条", R.drawable.ic_chevron_right) { onToggle() }
                    Spacer(Modifier.width(8.dp))
                }
                Box(
                    Modifier.size(28.dp).clip(CircleShape).background(c.greyLighten5)
                        .border(0.5.dp, c.dividerLight, CircleShape)
                        .pressClickable(pressedAlpha = 0.64f) { confirmClear = true },
                    contentAlignment = Alignment.Center
                ) { ResIcon(R.drawable.ic_close, "清除该组", Modifier.size(14.dp), c.greyDarken2) }
            }
        }
        Spacer(Modifier.height(8.dp))
        if (expanded) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                groupItems.forEach { item ->
                    SwipeMessage(item, onPin = { onPin(item) }, onDelete = { onDelete(item) })
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                    Capsule("查看全部 ${groupItems.size} 条", R.drawable.ic_chevron_right) { onViewAll() }
                }
            }
        } else {
            // Collapsed: top card + up to 2 stacked cards peeking behind
            // (8dp drop each, scaleX 0.96 / 0.92, dark overlay 0.02 / 0.03).
            val stack = minOf(2, groupItems.size - 1)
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SwipeMessage(item: MessageItem, showGroupTag: Boolean = false, onPin: () -> Unit, onDelete: () -> Unit) {
    val c = LocalBark.current
    val state = rememberSwipeToDismissBoxState(confirmValueChange = { value ->
        when (value) {
            SwipeToDismissBoxValue.StartToEnd -> onPin()
            SwipeToDismissBoxValue.EndToStart -> onDelete()
            SwipeToDismissBoxValue.Settled -> {}
        }
        false // snap back; list state already updated
    })
    SwipeToDismissBox(
        state = state,
        backgroundContent = {
            val dir = state.dismissDirection
            Box(
                Modifier.fillMaxSize().clip(RoundedCornerShape(10.dp))
                    .background(
                        when (dir) {
                            SwipeToDismissBoxValue.StartToEnd -> c.blue
                            SwipeToDismissBoxValue.EndToStart -> Color(0xFFCF222E)
                            else -> Color.Transparent
                        }
                    )
                    .padding(horizontal = 16.dp),
                contentAlignment = if (dir == SwipeToDismissBoxValue.EndToStart)
                    Alignment.CenterEnd else Alignment.CenterStart
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (dir == SwipeToDismissBoxValue.StartToEnd) {
                        ResIcon(R.drawable.ic_pin, null, Modifier.size(18.dp), Color.White)
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (item.pinned) "取消置顶" else "置顶",
                            fontSize = 14.sp, fontWeight = FontWeight.Normal, color = Color.White
                        )
                    } else if (dir == SwipeToDismissBoxValue.EndToStart) {
                        Text("删除", fontSize = 14.sp, fontWeight = FontWeight.Normal, color = Color.White)
                        Spacer(Modifier.width(6.dp))
                        Image(
                            painterResource(R.drawable.ic_delete), null,
                            Modifier.size(18.dp), colorFilter = ColorFilter.tint(Color.White)
                        )
                    }
                }
            }
        }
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
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(c.card)
            .border(0.5.dp, c.border, RoundedCornerShape(10.dp))
    ) {
        Column(
            Modifier.fillMaxWidth()
                .then(
                    if (ghost) Modifier.graphicsLayer { alpha = 0f }
                    else Modifier.combinedClickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { if (item.url.isNotBlank()) openUrl(ctx, item.url) },
                        onLongClick = { menu = true }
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
                    if (showGroupTag && item.group.isNotBlank()) {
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
                    color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                (if (item.pinned) "置顶 · " else "") + relativeTime(item.time),
                fontSize = 11.sp, fontWeight = FontWeight.Normal, color = c.greyBase
            )
            if (!ghost) {
                DropdownMenu(menu, { menu = false }) {
                    DropdownMenuItem(
                        text = { Text(if (item.pinned) "取消置顶" else "置顶") },
                        onClick = { menu = false; onPin() })
                    DropdownMenuItem(
                        text = { Text("删除") },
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
        AlertDialog(
            onDismissRequest = { showImportExport = false },
            containerColor = c.card,
            title = { Text("导入 / 导出", fontSize = 17.sp, fontWeight = FontWeight.Medium, color = c.text) },
            text = {
                Text(
                    "将 $count 条历史消息导出为 JSON 文件，或从 JSON 文件导入（追加，不覆盖现有消息）。",
                    fontSize = 13.sp, color = c.secondary
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showImportExport = false
                    exportLauncher.launch("bark-history.json")
                }) { Text("导出", color = c.blueDarken1) }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        showImportExport = false
                        importLauncher.launch(arrayOf("application/json", "text/plain"))
                    }) { Text("导入", color = c.blueDarken1) }
                    TextButton(onClick = { showImportExport = false }) {
                        Text("取消", color = c.secondary)
                    }
                }
            }
        )
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(scrollState).statusBarsPadding()
            .padding(horizontal = 16.dp).padding(top = 16.dp, bottom = 96.dp)
    ) {
        Text("设置", fontSize = 34.sp, fontWeight = FontWeight.Bold, color = c.text)
        Spacer(Modifier.height(16.dp))

        SectionHeader("历史消息")
        SettingsGroup {
            Row(
                Modifier.fillMaxWidth().height(44.dp)
                    .pressClickable(pressedAlpha = 0.64f) { showImportExport = true }
                    .padding(horizontal = 13.dp),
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
                Modifier.fillMaxWidth().height(44.dp).padding(horizontal = 13.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "默认归档", fontSize = 17.sp, fontWeight = FontWeight.Normal,
                    color = c.text, modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = archiveByDefault,
                    onCheckedChange = {
                        archiveByDefault = it
                        prefs.edit().putBoolean("archive_by_default", it).apply()
                    },
                    colors = SwitchDefaults.colors(
                        checkedTrackColor = c.switchGreen,
                        checkedThumbColor = Color.White,
                        checkedBorderColor = c.switchGreen,
                        uncheckedTrackColor = c.greyLighten5,
                        uncheckedThumbColor = Color.White,
                        uncheckedBorderColor = c.border
                    )
                )
            }
            Text(
                "未传 isArchive 参数时，默认把通知保存到本地历史消息。",
                fontSize = 12.sp, fontWeight = FontWeight.Normal, color = c.secondary,
                modifier = Modifier.padding(start = 13.dp, end = 13.dp, bottom = 12.dp)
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
                        .padding(horizontal = 13.dp, vertical = 10.dp)
                )
                GroupDivider()
            } else if (fetching && token.isEmpty()) {
                Text(
                    "正在获取 FCM Token…", fontSize = 13.sp, color = c.secondary,
                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 10.dp)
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
                modifier = Modifier.padding(start = 13.dp, end = 13.dp, bottom = 12.dp)
            )
        }

        if (previewCount == null) {
        SectionHeader("说明")
        SettingsGroup {
            Text(
                "官方 api.day.app 仅支持 APNs，实际收 FCM 推送需配合支持 FCM 的自建服务端。",
                fontSize = 13.sp, fontWeight = FontWeight.Normal, color = c.secondary,
                modifier = Modifier.padding(horizontal = 13.dp, vertical = 10.dp)
            )
        }

        }
        SectionHeader("其他")
        SettingsGroup {
            SettingRow("常见问题", "") { openUrl(ctx, "https://github.com/Finb/Bark") }
            GroupDivider()
            SettingRow("推送参数文档", "") { openUrl(ctx, "https://bark.day.app/#/tutorial") }
            GroupDivider()
            SettingRow("源代码", "") {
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
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(c.card)
            .border(0.5.dp, c.border, RoundedCornerShape(10.dp)),
        content = content
    )
}

@Composable
fun GroupDivider() {
    val c = LocalBark.current
    Box(Modifier.padding(start = 13.dp).fillMaxWidth().height(0.5.dp).background(c.dividerLight))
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
            .then(if (onClick != null) Modifier.pressClickable(pressedAlpha = 0.64f) { onClick() } else Modifier)
            .padding(horizontal = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label, fontSize = 17.sp, fontWeight = FontWeight.Normal,
            color = c.text, modifier = Modifier.weight(1f)
        )
        if (value.isNotEmpty())
            Text(value, fontSize = 15.sp, fontWeight = FontWeight.Normal, color = valueColor ?: c.secondary)
        if (onClick != null) ResIcon(R.drawable.ic_chevron_right, null, Modifier.size(16.dp), c.greyBase)
    }
}

// ---------------------------------------------------------------- sub-pages

@Composable
fun SubPageScaffold(title: String, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val c = LocalBark.current
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding()
            .padding(horizontal = 16.dp).padding(top = 16.dp, bottom = 96.dp)
    ) {
        Box(
            Modifier.size(40.dp).clip(CircleShape).background(c.card)
                .border(0.5.dp, c.border, CircleShape)
                .pressClickable { onBack() },
            contentAlignment = Alignment.Center
        ) {
            Box(Modifier.graphicsLayer { rotationZ = 180f }) {
                ResIcon(R.drawable.ic_chevron_right, "返回", Modifier.size(18.dp), c.text)
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(title, fontSize = 34.sp, fontWeight = FontWeight.Bold, color = c.text)
        Spacer(Modifier.height(16.dp))
        content()
    }
}

@Composable
fun ServersPage(
    servers: List<String>,
    currentServer: String,
    onServersChange: (List<String>, String) -> Unit,
    onBack: () -> Unit
) {
    val c = LocalBark.current
    val ctx = LocalContext.current
    var input by remember { mutableStateOf("") }
    SubPageScaffold("服务器列表", onBack) {
        SettingsGroup {
            servers.forEachIndexed { i, server ->
                Row(
                    Modifier.fillMaxWidth().height(52.dp)
                        .pressClickable(pressedAlpha = 0.64f) { onServersChange(servers, server) }
                        .padding(horizontal = 13.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(server, fontSize = 17.sp, fontWeight = FontWeight.Normal, color = c.text)
                        if (server == "api.day.app")
                            Text(
                                "官方服务器（仅 APNs）", fontSize = 12.sp,
                                fontWeight = FontWeight.Normal, color = c.secondary
                            )
                    }
                    if (server == currentServer)
                        ResIcon(R.drawable.ic_check, "当前服务器", Modifier.size(20.dp), c.blueDarken1)
                    if (server != "api.day.app") {
                        Spacer(Modifier.width(12.dp))
                        Box(
                            Modifier.size(32.dp).clip(CircleShape)
                                .pressClickable {
                                    val list = servers - server
                                    onServersChange(
                                        list,
                                        if (currentServer == server) "api.day.app" else currentServer
                                    )
                                    Toast.makeText(ctx, "已删除 $server", Toast.LENGTH_SHORT).show()
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                painterResource(R.drawable.ic_delete), "删除",
                                Modifier.size(18.dp), colorFilter = ColorFilter.tint(c.greyBase)
                            )
                        }
                    }
                }
                if (i < servers.lastIndex) GroupDivider()
            }
        }
        Spacer(Modifier.height(16.dp))
        CardBox {
            Text("添加服务器", fontSize = 17.sp, fontWeight = FontWeight.Medium, color = c.text)
            Spacer(Modifier.height(6.dp))
            Text(
                "自建 Bark 服务端域名。实际收 FCM 推送需服务端支持 FCM 转发。",
                fontSize = 13.sp, fontWeight = FontWeight.Normal, color = c.secondary
            )
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                input, { input = it }, singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("bark.example.com", color = c.greyBase) },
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
                        val s = normalizeServer(input)
                        if (s.isNotEmpty()) {
                            onServersChange(if (s in servers) servers else servers + s, s)
                            input = ""
                            Toast.makeText(ctx, "已切换到 $s", Toast.LENGTH_SHORT).show()
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Text("添加并切换", fontSize = 15.sp, fontWeight = FontWeight.Normal, color = c.text)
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
    var key by remember { mutableStateOf(prefs.getString("enc_key", "") ?: "") }
    var iv by remember { mutableStateOf(prefs.getString("enc_iv", "") ?: "") }
    SubPageScaffold("加密设置", onBack) {
        SettingsGroup {
            Row(
                Modifier.fillMaxWidth().height(44.dp).padding(horizontal = 13.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "启用加密推送", fontSize = 17.sp, fontWeight = FontWeight.Normal,
                    color = c.text, modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = enabled,
                    onCheckedChange = {
                        enabled = it
                        prefs.edit().putBoolean("enc_enabled", it).apply()
                    },
                    colors = SwitchDefaults.colors(
                        checkedTrackColor = c.switchGreen,
                        checkedThumbColor = Color.White,
                        checkedBorderColor = c.switchGreen,
                        uncheckedTrackColor = c.greyLighten5,
                        uncheckedThumbColor = Color.White,
                        uncheckedBorderColor = c.border
                    )
                )
            }
            Text(
                "与 Bark iOS 一致：AES 加密的 ciphertext 字段，支持 CBC/ECB/GCM，Key 需为 16/24/32 字符；IV 规则 CBC 16 字符、GCM 12 字符、ECB 不用 IV，推送里带的 iv 优先。",
                fontSize = 12.sp, fontWeight = FontWeight.Normal, color = c.secondary,
                modifier = Modifier.padding(start = 13.dp, end = 13.dp, bottom = 12.dp)
            )
        }
        Spacer(Modifier.height(16.dp))
        CardBox {
            Text("Key", fontSize = 15.sp, fontWeight = FontWeight.Normal, color = c.text)
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                key, { key = it }, singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("16/24/32 字符", color = c.greyBase) },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = c.background, unfocusedContainerColor = c.background,
                    focusedBorderColor = c.border, unfocusedBorderColor = c.border,
                    focusedTextColor = c.text, unfocusedTextColor = c.text
                )
            )
            Spacer(Modifier.height(14.dp))
            Text("IV（可选）", fontSize = 15.sp, fontWeight = FontWeight.Normal, color = c.text)
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                iv, { iv = it }, singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("CBC 16 / GCM 12 字符，ECB 留空", color = c.greyBase) },
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = c.background, unfocusedContainerColor = c.background,
                    focusedBorderColor = c.border, unfocusedBorderColor = c.border,
                    focusedTextColor = c.text, unfocusedTextColor = c.text
                )
            )
            Spacer(Modifier.height(14.dp))
            Box(
                Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(18.dp))
                    .background(c.button).border(0.5.dp, c.border, RoundedCornerShape(18.dp))
                    .pressClickable {
                        if (key.length !in listOf(0, 16, 24, 32)) {
                            Toast.makeText(ctx, "Key 长度需为 16/24/32 字符", Toast.LENGTH_SHORT).show()
                        } else if (iv.isNotEmpty() && iv.length !in listOf(12, 16)) {
                            Toast.makeText(ctx, "IV 长度需为 12（GCM）或 16（CBC）字符", Toast.LENGTH_SHORT).show()
                        } else {
                            prefs.edit().putString("enc_key", key).putString("enc_iv", iv).apply()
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
                        .padding(horizontal = 13.dp),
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
                    .padding(horizontal = 13.dp),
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
            modifier = Modifier.padding(horizontal = 13.dp)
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
