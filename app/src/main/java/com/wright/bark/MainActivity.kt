package com.wright.bark

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.ManageAccounts
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.google.firebase.messaging.FirebaseMessaging
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.concurrent.thread

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        ensureChannel(this)
        setContent { BarkTheme { BarkApp() } }
    }
}

fun ensureChannel(c: Context) {
    if (Build.VERSION.SDK_INT >= 26) {
        val nm = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (nm.getNotificationChannel("bark_default") == null)
            nm.createNotificationChannel(NotificationChannel("bark_default", "Bark 推送", NotificationManager.IMPORTANCE_HIGH))
    }
}

@Composable
fun BarkApp() {
    val c = LocalBark.current
    val ctx = LocalContext.current
    var tab by remember { mutableIntStateOf(0) }
    var token by remember { mutableStateOf(HistoryStore.prefs(ctx).getString("fcm_token", "") ?: "") }
    var tokenError by remember { mutableStateOf(HistoryStore.prefs(ctx).getString("token_error", "") ?: "") }
    var fetching by remember { mutableStateOf(false) }

    fun fetchToken() {
        if (fetching) return
        fetching = true; tokenError = ""
        var done = false
        Handler(Looper.getMainLooper()).postDelayed({
            if (!done) {
                done = true; fetching = false
                tokenError = "获取超时（15 秒无响应），多为 GMS 连不上 FCM 服务器，检查网络/代理后点此重试"
                HistoryStore.prefs(ctx).edit().putString("token_error", tokenError).apply()
            }
        }, 15000)
        try {
            FirebaseMessaging.getInstance().token
                .addOnSuccessListener { t ->
                    if (!done) { done = true; fetching = false; token = t ?: ""; tokenError = ""
                        HistoryStore.prefs(ctx).edit().putString("fcm_token", token).remove("token_error").apply() }
                }
                .addOnFailureListener { e ->
                    if (!done) { done = true; fetching = false
                        tokenError = "获取失败：${e.message ?: e.javaClass.simpleName}，点此重试"
                        HistoryStore.prefs(ctx).edit().putString("token_error", tokenError).apply() }
                }
        } catch (e: Exception) {
            if (!done) { done = true; fetching = false; tokenError = "获取失败：${e.message}，点此重试" }
        }
    }
    LaunchedEffect(Unit) { if (token.isEmpty()) fetchToken() }

    Box(Modifier.fillMaxSize().background(c.background)) {
        when (tab) {
            0 -> HomePage(token, tokenError, fetching, ::fetchToken)
            1 -> HistoryPage()
            else -> SettingsPage(token, tokenError, fetching, ::fetchToken)
        }
        FloatingTabBar(tab, { tab = it }, Modifier.align(Alignment.BottomCenter))
    }
}

@Composable
fun FloatingTabBar(tab: Int, onTab: (Int) -> Unit, modifier: Modifier = Modifier) {
    val c = LocalBark.current
    val items = listOf("服务器" to R.drawable.ic_tab_service, "历史消息" to null, "设置" to R.drawable.ic_tab_settings)
    Row(
        modifier.padding(horizontal = 36.dp).padding(bottom = 12.dp)
            .navigationBarsPadding()
            .shadow(10.dp, RoundedCornerShape(32.dp))
            .clip(RoundedCornerShape(32.dp))
            .background(c.card)
            .border(0.5.dp, c.border, RoundedCornerShape(32.dp))
            .padding(6.dp)
            .height(56.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        items.forEachIndexed { i, (label, res) ->
            val selected = tab == i
            Column(
                Modifier.weight(1f).fillMaxHeight()
                    .clip(RoundedCornerShape(28.dp))
                    .background(if (selected) c.tabSelectedBg else Color.Transparent)
                    .clickable { onTab(i) },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                val tint = if (selected) c.text else c.greyBase
                if (res != null) Image(painterResource(res), label, Modifier.size(24.dp),
                    colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(tint))
                else Icon(Icons.Filled.History, label, Modifier.size(24.dp), tint = tint)
                Text(label, fontSize = 11.sp, color = tint,
                    fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal)
            }
        }
    }
}

@Composable
fun CardBox(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val c = LocalBark.current
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(c.card)
            .border(0.5.dp, c.border, RoundedCornerShape(22.dp)).padding(16.dp),
        content = content
    )
}

fun copyText(ctx: Context, label: String, text: String) {
    (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager)
        .setPrimaryClip(ClipData.newPlainText(label, text))
    Toast.makeText(ctx, "已复制", Toast.LENGTH_SHORT).show()
}
fun openUrl(ctx: Context, url: String) {
    try { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
    catch (e: Exception) { Toast.makeText(ctx, "无法打开链接", Toast.LENGTH_SHORT).show() }
}

@Composable
fun HomePage(token: String, tokenError: String, fetching: Boolean, retry: () -> Unit) {
    val c = LocalBark.current
    val ctx = LocalContext.current
    var granted by remember { mutableStateOf(
        Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    var mode by remember { mutableStateOf("GET") }
    var testResult by remember { mutableStateOf("") }
    val key = token.ifEmpty { "<设备Key>" }
    val url = "https://api.day.app/$key/title/body?group=example&ttl=600"
    val command = when (mode) {
        "POST" -> "curl -X POST https://api.day.app/$key -H \"Content-Type: application/json\" -d '{\"title\":\"title\",\"body\":\"body\",\"group\":\"example\"}'"
        "JSON" -> "{\"device_key\":\"$key\",\"title\":\"title\",\"body\":\"body\",\"group\":\"example\"}"
        else -> "curl -X GET $url"
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .statusBarsPadding().padding(horizontal = 16.dp)
            .padding(top = 16.dp, bottom = 110.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("api.day.app", fontSize = 34.sp, fontWeight = FontWeight.Bold, color = c.text, modifier = Modifier.weight(1f))
            Box(Modifier.size(40.dp).clip(CircleShape).background(c.card)
                .border(0.5.dp, c.border, CircleShape)
                .clickable { Toast.makeText(ctx, "添加服务器", Toast.LENGTH_SHORT).show() },
                contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.Add, "添加", Modifier.size(22.dp), tint = c.text)
            }
        }

        // Permission card
        CardBox {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(44.dp).clip(CircleShape).background(if (granted) c.greenBg else c.orangeBg),
                    contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.NotificationsActive, null, Modifier.size(20.dp),
                        tint = if (granted) c.green else c.orange)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(if (granted) "通知权限已开启" else "通知权限未开启",
                        fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = c.text)
                    Text(if (granted) "现在可以正常接收消息推送" else "开启后才能正常接收消息推送",
                        fontSize = 13.sp, color = c.secondary)
                }
                if (!granted) {
                    Box(Modifier.height(36.dp).clip(RoundedCornerShape(18.dp)).background(c.orangeBg)
                        .clickable {
                            if (Build.VERSION.SDK_INT >= 33) launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            else ctx.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                .putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName))
                        }.padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
                        Text("去设置", fontSize = 15.sp, color = c.orange)
                    }
                }
            }
        }

        // Example card
        CardBox {
            Text("使用示例", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = c.text)
            Spacer(Modifier.height(14.dp))
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.codePanel)
                .clickable(enabled = tokenError.isNotEmpty()) { retry() }
                .padding(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("bash", fontSize = 10.sp, fontWeight = FontWeight.SemiBold,
                        fontFamily = FontFamily.Monospace, color = c.secondary, modifier = Modifier.weight(1f))
                    listOf("GET", "POST", "JSON").forEach { m ->
                        Text(m, fontSize = 11.sp, fontFamily = FontFamily.Monospace,
                            fontWeight = if (mode == m) FontWeight.Bold else FontWeight.SemiBold,
                            color = if (mode == m) c.text else c.greyBase,
                            modifier = Modifier.clickable { mode = m }.padding(start = 14.dp))
                    }
                }
                Spacer(Modifier.height(6.dp))
                if (tokenError.isNotEmpty()) {
                    Text(tokenError, fontSize = 13.sp, color = Color(0xFFCF222E), fontWeight = FontWeight.Medium)
                } else if (token.isEmpty()) {
                    Text(if (fetching) "正在获取 FCM Token…" else "尚未获取 FCM Token，点此重试",
                        fontSize = 12.sp, fontFamily = FontFamily.Monospace, color = c.secondary,
                        modifier = Modifier.clickable { retry() })
                } else {
                    Text(buildAnnotatedString {
                        val parts = command.split(" ")
                        parts.forEachIndexed { i, p ->
                            if (i > 0) append(" ")
                            when {
                                p == "curl" -> withStyle(SpanStyle(color = c.command)) { append(p) }
                                p.startsWith("-") -> withStyle(SpanStyle(color = c.flag)) { append(p) }
                                p.startsWith("http") -> withStyle(SpanStyle(color = c.string)) { append(p) }
                                else -> append(p)
                            }
                        }
                    }, fontSize = 12.sp, fontFamily = FontFamily.Monospace, color = c.text, lineHeight = 17.sp)
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                // Split copy button
                var menu by remember { mutableStateOf(false) }
                Row(Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(18.dp)).background(c.button)
                    .border(0.5.dp, c.border, RoundedCornerShape(18.dp)),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text("复制", fontSize = 15.sp, color = c.text,
                        modifier = Modifier.weight(1f).clickable { copyText(ctx, "command", command) }
                            .padding(start = 14.dp))
                    Box(Modifier.width(1.dp).height(24.dp).background(c.divider))
                    Box(Modifier.width(42.dp).fillMaxHeight().clickable { menu = true },
                        contentAlignment = Alignment.Center) {
                        Image(painterResource(R.drawable.ic_chevron_down), "更多", Modifier.size(18.dp),
                            colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(c.text))
                        DropdownMenu(menu, { menu = false }) {
                            DropdownMenuItem(text = { Text("复制完整命令") },
                                onClick = { menu = false; copyText(ctx, "command", command) })
                            DropdownMenuItem(text = { Text("仅复制 URL") },
                                onClick = { menu = false; copyText(ctx, "url", url) })
                            DropdownMenuItem(text = { Text("仅复制设备 Key") },
                                onClick = { menu = false; copyText(ctx, "key", token) })
                        }
                    }
                }
                Row(Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(18.dp)).background(c.button)
                    .border(0.5.dp, c.border, RoundedCornerShape(18.dp))
                    .clickable {
                        if (token.isEmpty()) { testResult = "发送失败：尚未获取设备 Key，先解决上方 Token 获取问题"; return@clickable }
                        testResult = "正在发送…"
                        thread {
                            val r = try {
                                val conn = URL("https://api.day.app/$token/Bark测试/这是一条测试推送?group=example")
                                    .openConnection() as HttpURLConnection
                                conn.connectTimeout = 10000; conn.readTimeout = 10000
                                val code = conn.responseCode
                                val bodyText = try { conn.inputStream.bufferedReader().readText() }
                                    catch (e: Exception) { conn.errorStream?.bufferedReader()?.readText() ?: "" }
                                "服务器响应 $code：${bodyText.take(120)}（注：api.day.app 仅支持 APNs，FCM 需自建服务端）"
                            } catch (e: Exception) { "发送失败：${e.message}" }
                            Handler(Looper.getMainLooper()).post { testResult = r }
                        }
                    }.padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text("发送测试", fontSize = 15.sp, color = c.text, modifier = Modifier.weight(1f))
                    Icon(Icons.AutoMirrored.Filled.Send, null, Modifier.size(18.dp), tint = c.text)
                }
            }
            if (testResult.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Text(testResult, fontSize = 13.sp, color = c.secondary)
            }
        }

        // Settings entry card
        CardBox {
            val rows = listOf(
                Triple("服务器列表", Icons.Filled.Dns, c.accentBlue to Color(0xFF2196F3)),
                Triple("加密设置", Icons.Filled.Key, c.accentTeal to Color(0xFF0097A7)),
                Triple("自定义铃声", Icons.Filled.VolumeUp, c.accentOrange to Color(0xFFEF7D1A))
            )
            rows.forEachIndexed { i, (label, icon, colors) ->
                Row(Modifier.fillMaxWidth().height(44.dp)
                    .clickable { Toast.makeText(ctx, label, Toast.LENGTH_SHORT).show() },
                    verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(32.dp).clip(RoundedCornerShape(8.dp)).background(colors.first),
                        contentAlignment = Alignment.Center) {
                        Icon(icon, label, Modifier.size(18.dp), tint = colors.second)
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(label, fontSize = 17.sp, color = c.text, modifier = Modifier.weight(1f))
                    Icon(Icons.Filled.ChevronRight, null, Modifier.size(16.dp), tint = c.greyBase)
                }
                if (i < rows.lastIndex) {
                    Box(Modifier.padding(start = 44.dp).fillMaxWidth().height(0.5.dp).background(c.divider))
                    Spacer(Modifier.height(4.dp))
                }
            }
        }

        // Documents card
        CardBox {
            Text("文档与示例", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = c.text)
            Spacer(Modifier.height(6.dp))
            Text("查看推送参数和常见问题", fontSize = 15.sp, color = c.secondary)
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                DocButton("推送参数", Icons.Filled.MenuBook, Modifier.weight(1f)) {
                    openUrl(ctx, "https://bark.day.app/#/tutorial")
                }
                DocButton("常见问题", Icons.Outlined.HelpOutline, Modifier.weight(1f)) {
                    openUrl(ctx, "https://github.com/Finb/Bark")
                }
            }
        }
    }
}

@Composable
fun DocButton(label: String, icon: ImageVector, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val c = LocalBark.current
    Row(modifier.height(44.dp).clip(RoundedCornerShape(18.dp)).background(c.button)
        .border(0.5.dp, c.border, RoundedCornerShape(18.dp)).clickable { onClick() }
        .padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = 15.sp, color = c.text, modifier = Modifier.weight(1f))
        Icon(icon, label, Modifier.size(18.dp), tint = c.text)
    }
}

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

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HistoryPage() {
    val c = LocalBark.current
    val ctx = LocalContext.current
    var items by remember { mutableStateOf(HistoryStore.list(ctx)) }
    var query by remember { mutableStateOf("") }
    val shown = items.filter { query.isEmpty() || (it.title + it.subtitle + it.body).contains(query, true) }
    Column(Modifier.fillMaxSize().statusBarsPadding().padding(top = 16.dp)) {
        Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("历史消息", fontSize = 34.sp, fontWeight = FontWeight.Bold, color = c.text, modifier = Modifier.weight(1f))
            if (items.isNotEmpty()) IconButton(onClick = { HistoryStore.clear(ctx); items = emptyList() }) {
                Image(painterResource(R.drawable.ic_delete), "清空", Modifier.size(22.dp),
                    colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(c.text))
            }
        }
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            placeholder = { Text("搜索", color = c.greyBase) },
            leadingIcon = { Icon(Icons.Filled.Search, null, tint = c.greyBase) },
            singleLine = true, shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = c.card, unfocusedContainerColor = c.card,
                focusedBorderColor = c.border, unfocusedBorderColor = c.border,
                focusedTextColor = c.text, unfocusedTextColor = c.text))
        Spacer(Modifier.height(12.dp))
        if (shown.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(bottom = 110.dp), contentAlignment = Alignment.Center) {
                Text(if (items.isEmpty()) "暂无历史消息" else "没有匹配的消息", fontSize = 15.sp, color = c.secondary)
            }
        } else {
            LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 110.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(shown, key = { it.id }) { item ->
                    var menu by remember { mutableStateOf(false) }
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(c.card)
                        .border(0.5.dp, c.border, RoundedCornerShape(10.dp))
                        .combinedClickable(
                            onClick = { if (item.url.isNotBlank()) openUrl(ctx, item.url) },
                            onLongClick = { menu = true })
                        .padding(start = 12.dp, end = 12.dp, top = 16.dp, bottom = 12.dp)) {
                        if (item.title.isNotBlank()) {
                            Text(item.title, fontSize = 16.sp, fontWeight = FontWeight.Medium, color = c.text)
                            Spacer(Modifier.height(6.dp))
                        }
                        if (item.subtitle.isNotBlank()) {
                            Text(item.subtitle, fontSize = 16.sp, fontWeight = FontWeight.Medium, color = c.text)
                            Spacer(Modifier.height(6.dp))
                        }
                        if (item.body.isNotBlank()) Text(item.body, fontSize = 14.sp, color = c.text)
                        if (item.url.isNotBlank()) {
                            Spacer(Modifier.height(8.dp))
                            Text(item.url, fontSize = 14.sp, color = c.blueDarken1,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Spacer(Modifier.height(8.dp))
                        Text((if (item.pinned) "置顶 · " else "") + relativeTime(item.time),
                            fontSize = 11.sp, fontWeight = FontWeight.Medium, color = c.greyBase)
                        DropdownMenu(menu, { menu = false }) {
                            DropdownMenuItem(text = { Text(if (item.pinned) "取消置顶" else "置顶") },
                                onClick = { menu = false; HistoryStore.setPinned(ctx, item.id, !item.pinned); items = HistoryStore.list(ctx) })
                            DropdownMenuItem(text = { Text("删除") },
                                onClick = { menu = false; HistoryStore.delete(ctx, item.id); items = HistoryStore.list(ctx) })
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsPage(token: String, tokenError: String, fetching: Boolean, retry: () -> Unit) {
    val c = LocalBark.current
    val ctx = LocalContext.current
    val count = remember { HistoryStore.list(ctx).size }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding()
        .padding(horizontal = 16.dp).padding(top = 16.dp, bottom = 110.dp)) {
        Text("设置", fontSize = 34.sp, fontWeight = FontWeight.Bold, color = c.text)
        Spacer(Modifier.height(16.dp))

        SectionHeader("历史消息")
        SettingsGroup {
            SettingRow("历史消息", "$count 条")
        }
        SectionHeader("信息")
        SettingsGroup {
            SettingRow("Device Token",
                if (token.isEmpty()) "未获取" else token.take(8) + "…" + token.takeLast(4)) {
                if (token.isNotEmpty()) copyText(ctx, "token", token) else retry()
            }
            GroupDivider()
            if (tokenError.isNotEmpty()) {
                Text(tokenError, fontSize = 13.sp, color = Color(0xFFCF222E),
                    modifier = Modifier.clickable { retry() }.padding(horizontal = 13.dp, vertical = 10.dp))
                GroupDivider()
            } else if (fetching && token.isEmpty()) {
                Text("正在获取 FCM Token…", fontSize = 13.sp, color = c.secondary,
                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 10.dp))
                GroupDivider()
            }
            SettingRow("重试获取 Token", "") { retry() }
        }
        SectionHeader("说明")
        SettingsGroup {
            Text("官方 api.day.app 仅支持 APNs，实际收 FCM 推送需配合支持 FCM 的自建服务端。",
                fontSize = 13.sp, color = c.secondary,
                modifier = Modifier.padding(horizontal = 13.dp, vertical = 10.dp))
        }
        SectionHeader("其他")
        SettingsGroup {
            SettingRow("推送参数", "") { openUrl(ctx, "https://bark.day.app/#/tutorial") }
            GroupDivider()
            SettingRow("源代码", "") { openUrl(ctx, "https://github.com/zhuzihao130619-tech/bark-android") }
            GroupDivider()
            SettingRow("Bark 原仓库", "") { openUrl(ctx, "https://github.com/Finb/Bark") }
        }
        Spacer(Modifier.height(24.dp))
        Text("Bark Android 1.1.0\nUI 复刻自 Finb/Bark（MIT）",
            fontSize = 12.sp, color = c.secondary, lineHeight = 18.sp,
            modifier = Modifier.fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

@Composable
fun SectionHeader(text: String) {
    val c = LocalBark.current
    Text(text, fontSize = 12.sp, color = c.secondary,
        modifier = Modifier.padding(start = 13.dp, end = 13.dp, top = 12.dp, bottom = 12.dp))
}
@Composable
fun SettingsGroup(content: @Composable ColumnScope.() -> Unit) {
    val c = LocalBark.current
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(c.card)
        .border(0.5.dp, c.border, RoundedCornerShape(10.dp)), content = content)
}
@Composable
fun GroupDivider() {
    val c = LocalBark.current
    Box(Modifier.padding(start = 13.dp).fillMaxWidth().height(0.5.dp).background(c.dividerLight))
}
@Composable
fun SettingRow(label: String, value: String, onClick: (() -> Unit)? = null) {
    val c = LocalBark.current
    Row(Modifier.fillMaxWidth().height(44.dp)
        .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
        .padding(horizontal = 13.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = 17.sp, color = c.text, modifier = Modifier.weight(1f))
        if (value.isNotEmpty()) Text(value, fontSize = 15.sp, color = c.secondary)
        if (onClick != null) Icon(Icons.Filled.ChevronRight, null, Modifier.size(16.dp), tint = c.greyBase)
    }
}
