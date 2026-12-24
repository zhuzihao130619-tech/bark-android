package com.wright.bark

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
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
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.google.firebase.messaging.FirebaseMessaging
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread
import org.json.JSONArray

// MIT License — Copyright (c) 2018 Feng (Finb/Bark).
// Note: the default server shown is api.day.app (same as iOS), but the official
// api.day.app only speaks APNs; receiving FCM pushes needs a self-hosted
// FCM-capable server. "发送测试" requests the currently selected server.

class MainActivity : ComponentActivity() {
    private val openHistory = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        ensureChannel(this)
        openHistory.value = intent?.getBooleanExtra(EXTRA_OPEN_HISTORY, false) == true
        setContent { BarkTheme { BarkApp(openHistory) } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(EXTRA_OPEN_HISTORY, false)) openHistory.value = true
    }

    companion object { const val EXTRA_OPEN_HISTORY = "open_history" }
}

fun ensureChannel(
    c: Context,
    soundUri: Uri? = null,
    silent: Boolean = false,
    recreate: Boolean = false
) {
    if (Build.VERSION.SDK_INT < 26) return
    val nm = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    if (recreate) nm.deleteNotificationChannel("bark_default")
    if (nm.getNotificationChannel("bark_default") == null) {
        val ch = NotificationChannel("bark_default", "Bark 推送", NotificationManager.IMPORTANCE_HIGH)
        ch.enableVibration(true)
        when {
            silent -> ch.setSound(null, null)
            soundUri != null -> ch.setSound(
                soundUri,
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
        }
        nm.createNotificationChannel(ch)
    }
}

/** iOS-style press feedback: no ripple, alpha dip while pressed. */
@Composable
fun Modifier.pressClickable(
    enabled: Boolean = true,
    pressedAlpha: Float = 0.78f,
    disabledAlpha: Float = 0.45f,
    onClick: () -> Unit
): Modifier {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val target = when {
        !enabled -> disabledAlpha
        pressed -> pressedAlpha
        else -> 1f
    }
    val a by animateFloatAsState(target, label = "pressAlpha")
    return this
        .graphicsLayer { alpha = a }
        .clickable(interactionSource = interaction, indication = null, enabled = enabled, onClick = onClick)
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

/** Display form of the device key in code examples: first 12 + … + last 4.
 *  Never render the full FCM token in the UI. */
fun truncateKey(token: String): String {
    val t = token.trim()
    return if (t.length <= 17) t else t.take(12) + "…" + t.takeLast(4)
}

/** Strip any occurrence of the full token from server/error text before display. */
fun redactToken(text: String, token: String): String {
    val t = token.trim()
    if (t.isEmpty()) return text
    return text.replace(t, truncateKey(t))
        .replace(java.net.URLEncoder.encode(t, "UTF-8"), truncateKey(t))
}

/** Settings-page masking: first 2 + **** + last 4. */
fun maskToken(token: String): String =
    if (token.length <= 6) token else token.take(2) + "****" + token.takeLast(4)

fun normalizeServer(input: String): String = input.trim()
    .removePrefix("https://").removePrefix("http://").trimEnd('/')

fun serverBase(server: String): String =
    if (server.startsWith("http://") || server.startsWith("https://")) server else "https://$server"

@Composable
fun BarkApp(openHistory: State<Boolean>) {
    val c = LocalBark.current
    val ctx = LocalContext.current
    val prefs = remember { HistoryStore.prefs(ctx) }
    // Restore last tab; a notification tap forces the history tab.
    var tab by remember {
        mutableIntStateOf(if (openHistory.value) 1 else prefs.getInt("last_tab", 0).coerceIn(0, 2))
    }
    var scrollSignal by remember { mutableIntStateOf(0) }
    var token by remember { mutableStateOf(prefs.getString("fcm_token", "") ?: "") }
    var tokenError by remember { mutableStateOf(prefs.getString("token_error", "") ?: "") }
    var fetching by remember { mutableStateOf(false) }
    var servers by remember { mutableStateOf(ServerStore.load(ctx)) }
    var currentId by remember { mutableStateOf(ServerStore.currentId(ctx)) }
    var registering by remember { mutableStateOf(false) }
    var registerError by remember { mutableStateOf("") }
    val current = servers.firstOrNull { it.id == currentId } ?: servers.first()

    LaunchedEffect(openHistory.value) { if (openHistory.value) tab = 1 }

    fun selectTab(i: Int) {
        if (i == tab) scrollSignal++ // re-tap current tab: scroll to top
        else { tab = i; prefs.edit().putInt("last_tab", i).apply() }
    }
    fun updateServers(list: List<BarkServer>, curId: String) {
        val l = list.ifEmpty { listOf(ServerStore.newServer(ServerStore.DEFAULT_SERVER)) }
        val id = if (l.any { it.id == curId }) curId else l.first().id
        servers = l; currentId = id
        ServerStore.save(ctx, l, id)
    }
    /** iOS ServerManager.register: POST /register, store the returned short key. */
    fun registerServer(s: BarkServer, key: String = s.key, onDone: (String?) -> Unit = {}) {
        if (token.isEmpty()) { registerError = "尚未获取 FCM Token"; onDone(registerError); return }
        registering = true; registerError = ""
        thread {
            val r = ServerStore.register(s, token, key)
            Handler(Looper.getMainLooper()).post {
                registering = false
                when (r) {
                    is ServerStore.RegisterResult.Ok -> {
                        updateServers(servers.map { if (it.id == s.id) it.copy(key = r.key) else it }, currentId)
                        onDone(null)
                    }
                    is ServerStore.RegisterResult.Fail -> { registerError = r.message; onDone(r.message) }
                }
            }
        }
    }

    fun fetchToken() {
        if (fetching) return
        fetching = true; tokenError = ""
        var done = false
        Handler(Looper.getMainLooper()).postDelayed({
            if (!done) {
                done = true; fetching = false
                tokenError = "获取超时（15 秒无响应），多为 GMS 连不上 FCM 服务器，检查网络/代理后点此重试"
                prefs.edit().putString("token_error", tokenError).apply()
            }
        }, 15000)
        try {
            FirebaseMessaging.getInstance().token
                .addOnSuccessListener { t ->
                    if (!done) {
                        done = true; fetching = false; token = t ?: ""; tokenError = ""
                        prefs.edit().putString("fcm_token", token).remove("token_error").apply()
                    }
                }
                .addOnFailureListener { e ->
                    if (!done) {
                        done = true; fetching = false
                        tokenError = "获取失败：${e.message ?: e.javaClass.simpleName}，点此重试"
                        prefs.edit().putString("token_error", tokenError).apply()
                    }
                }
        } catch (e: Exception) {
            if (!done) { done = true; fetching = false; tokenError = "获取失败：${e.message}，点此重试" }
        }
    }
    LaunchedEffect(Unit) { if (token.isEmpty()) fetchToken() }
    // Register the selected server as soon as a token exists and it has no key yet.
    LaunchedEffect(token, currentId) {
        if (token.isNotEmpty() && current.key.isEmpty() && !registering) registerServer(current)
    }

    val hazeState = remember { dev.chrisbanes.haze.HazeState() }
    Box(Modifier.fillMaxSize().background(c.background)) {
        Box(Modifier.fillMaxSize().background(c.background).hazeSource(hazeState)) {
        when (tab) {
            0 -> HomePage(
                token = token, tokenError = tokenError, fetching = fetching, retry = ::fetchToken,
                servers = servers, current = current,
                onServersChange = ::updateServers,
                onRegister = { srv, key, done -> registerServer(srv, key, done) },
                registering = registering, registerError = registerError,
                scrollSignal = scrollSignal
            )
            1 -> HistoryPage(scrollSignal)
            else -> SettingsPage(token, tokenError, fetching, ::fetchToken, scrollSignal)
        }
        }
        FloatingTabBar(tab, ::selectTab, Modifier.align(Alignment.BottomCenter), hazeState)
    }
}

@Composable
fun FloatingTabBar(
    tab: Int, onTab: (Int) -> Unit, modifier: Modifier = Modifier,
    hazeState: dev.chrisbanes.haze.HazeState? = null
) {
    val c = LocalBark.current
    val items = listOf(
        "服务器" to R.drawable.ic_tab_service,
        "历史消息" to null,
        "设置" to R.drawable.ic_tab_settings
    )
    // Selection pill slides between tabs like the iOS 26 floating tab bar.
    val slot by androidx.compose.animation.core.animateFloatAsState(
        tab.toFloat(),
        androidx.compose.animation.core.spring(dampingRatio = 0.75f, stiffness = 420f),
        label = "tabPill"
    )
    val shape = RoundedCornerShape(31.dp)
    androidx.compose.foundation.layout.BoxWithConstraints(
        modifier.fillMaxWidth().navigationBarsPadding()
            .padding(horizontal = 20.dp).padding(bottom = 8.dp)
            .height(62.dp)
            .clip(shape)
            .then(
                if (hazeState != null) Modifier.hazeEffect(
                    hazeState,
                    dev.chrisbanes.haze.HazeStyle(
                        backgroundColor = c.background,
                        tint = dev.chrisbanes.haze.HazeTint(c.card.copy(alpha = 0.62f)),
                        blurRadius = 22.dp,
                        noiseFactor = 0f
                    )
                ) else Modifier.background(c.card)
            )
            .border(0.5.dp, c.border, shape)
            .padding(4.dp)
    ) {
        val slotW = maxWidth / items.size
        val pillW = minOf(88.dp, slotW)
        Box(
            Modifier.offset(x = slotW * slot + (slotW - pillW) / 2).width(pillW).fillMaxHeight()
                .clip(RoundedCornerShape(26.dp)).background(c.tabSelectedBg)
        )
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            items.forEachIndexed { i, (label, res) ->
                val selected = tab == i
                Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                    Column(
                        Modifier.width(pillW).fillMaxHeight()
                            .clip(RoundedCornerShape(26.dp))
                            .pressClickable(pressedAlpha = 0.64f) { onTab(i) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        val tint = if (selected) c.text else c.tabUnselected
                        if (res != null) Image(
                            painterResource(res), label, Modifier.size(23.dp),
                            colorFilter = ColorFilter.tint(tint)
                        ) else ResIcon(R.drawable.ic_history, label, Modifier.size(23.dp), tint)
                        Spacer(Modifier.height(2.dp))
                        Text(
                            label, fontSize = 10.sp, color = tint,
                            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal
                        )
                    }
                }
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

@Composable
fun ResIcon(res: Int, desc: String?, modifier: Modifier = Modifier, tint: Color) {
    Image(painterResource(res), desc, modifier, colorFilter = ColorFilter.tint(tint))
}

/**
 * Real request for「发送测试」, same as iOS HomeViewModel: the selected mode
 * with title/body/group=example/ttl=600. Blocking. Returns (code, body).
 */
fun sendExample(mode: String, base: String, key: String): Pair<Int, String> {
    val enc = { v: String -> java.net.URLEncoder.encode(v, "UTF-8") }
    val conn: HttpURLConnection = when (mode) {
        "POST" -> (URL("$base/$key").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"; doOutput = true
            setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
        }
        "JSON" -> (URL("$base/push").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"; doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
        }
        else -> URL("$base/$key/title/body?group=example&ttl=600").openConnection() as HttpURLConnection
    }
    conn.connectTimeout = 10000; conn.readTimeout = 10000
    try {
        when (mode) {
            "POST" -> conn.outputStream.use {
                it.write("title=title&body=body&group=example&ttl=600".toByteArray())
            }
            "JSON" -> conn.outputStream.use {
                it.write(org.json.JSONObject().apply {
                    put("device_key", key); put("title", "title"); put("body", "body")
                    put("group", "example"); put("ttl", 600)
                }.toString().toByteArray())
            }
        }
        val code = conn.responseCode
        val text = try { conn.inputStream.bufferedReader().readText() }
            catch (_: Exception) { conn.errorStream?.bufferedReader()?.readText() ?: "" }
        return code to text
    } finally { conn.disconnect() }
}

fun exampleCommand(mode: String, base: String, key: String): String = when (mode) {
    "POST" -> "curl -X POST '$base/$key' " +
        "-H 'Content-Type: application/x-www-form-urlencoded' " +
        "-d 'title=title&body=body&group=example&ttl=600'"
    "JSON" -> "curl -X POST '$base/push' " +
        "-H 'Content-Type: application/json' " +
        "-d '{\"device_key\":\"$key\",\"title\":\"title\",\"body\":\"body\",\"group\":\"example\",\"ttl\":600}'"
    else -> "curl -X GET '$base/$key/title/body?group=example&ttl=600'"
}

/**
 * Display-only command: non-breaking spaces in "curl -X GET 'https://…" so the
 * line never wraps right after GET; wrapping happens inside the URL instead.
 * Copy/test still use exampleCommand with normal spaces.
 */
fun displayCommand(mode: String, base: String, key: String): String =
    exampleCommand(mode, base, key)
        .replaceFirst("curl -X $mode '", "curl\u00A0-X\u00A0$mode\u00A0'")

@Composable
fun highlightedCommand(command: String): androidx.compose.ui.text.AnnotatedString {
    val c = LocalBark.current
    val regex = Regex("""(curl)|(-[A-Za-z]+)|('[^']*')""")
    return buildAnnotatedString {
        var last = 0
        for (m in regex.findAll(command)) {
            if (m.range.first > last) append(command.substring(last, m.range.first))
            val color = when {
                m.groupValues[1].isNotEmpty() -> c.command
                m.groupValues[2].isNotEmpty() -> c.flag
                else -> c.string
            }
            withStyle(SpanStyle(color = color)) { append(m.value) }
            last = m.range.last + 1
        }
        if (last < command.length) append(command.substring(last))
    }
}

@Composable
fun HomePage(
    token: String,
    tokenError: String,
    fetching: Boolean,
    retry: () -> Unit,
    servers: List<BarkServer> = listOf(BarkServer("preview", ServerStore.DEFAULT_SERVER, "")),
    current: BarkServer = servers.first(),
    onServersChange: (List<BarkServer>, String) -> Unit = { _, _ -> },
    onRegister: (BarkServer, String, (String?) -> Unit) -> Unit = { _, _, _ -> },
    registering: Boolean = false,
    registerError: String = "",
    scrollSignal: Int = 0,
    previewGranted: Boolean? = null
) {
    val c = LocalBark.current
    val ctx = LocalContext.current
    val haptics = LocalHapticFeedback.current
    var granted by remember {
        mutableStateOf(
            previewGranted ?: (Build.VERSION.SDK_INT < 33 ||
                ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED)
        )
    }
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted = it }
    var mode by remember { mutableStateOf("GET") }
    var testResult by remember { mutableStateOf("") }
    var subPage by remember { mutableStateOf<String?>(null) }
    var showAddServer by remember { mutableStateOf(false) }
    val scrollState = rememberScrollState()
    LaunchedEffect(scrollSignal) { if (scrollSignal > 0) scrollState.animateScrollTo(0) }


    val base = current.base
    val key = current.key
    val displayKey = key.ifEmpty { "<设备Key>" }
    val isOfficial = current.host == "api.day.app"

    if (showAddServer) {
        AddServerDialog(
            onDismiss = { showAddServer = false },
            onAdd = { raw ->
                val s = normalizeServer(raw)
                if (s.isNotEmpty()) {
                    val existing = servers.firstOrNull { it.host == s }
                    if (existing != null) onServersChange(servers, existing.id)
                    else {
                        val srv = ServerStore.newServer(raw)
                        onServersChange(servers + srv, srv.id)
                        onRegister(srv, "") { }
                    }
                }
                showAddServer = false
            }
        )
    }

    IosPushHost(
        page = subPage,
        onPopped = { subPage = null },
        base = {
    Box(Modifier.fillMaxSize()) {
            Column(
                Modifier.fillMaxSize().iosBounce().verticalScroll(scrollState)
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Column {
                    IosNavBarSpacer()
                    IosLargeTitle(current.displayName)
                }

                // Permission card
                CardBox {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(44.dp).clip(CircleShape)
                                .background(if (granted) c.greenBg else c.orangeBg),
                            contentAlignment = Alignment.Center
                        ) {
                            ResIcon(
                                R.drawable.ic_bell, null, Modifier.size(20.dp),
                                if (granted) c.green else c.orange
                            )
                            // Badge dot at the bell's top-right.
                            Box(
                                Modifier.align(Alignment.TopEnd).padding(top = 7.dp, end = 7.dp)
                                    .size(8.dp).clip(CircleShape).background(c.green)
                                    .border(1.5.dp, c.card, CircleShape)
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                if (granted) "通知权限已开启" else "通知权限未开启",
                                fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = c.text
                            )
                            Text(
                                if (granted) "现在可以正常接收消息推送" else "开启后才能正常接收消息推送",
                                fontSize = 13.sp, fontWeight = FontWeight.Normal, color = c.secondary
                            )
                        }
                        if (!granted) {
                            Box(
                                Modifier.height(36.dp).clip(RoundedCornerShape(18.dp)).background(c.orangeBg)
                                    .pressClickable {
                                        if (Build.VERSION.SDK_INT >= 33)
                                            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                        else ctx.startActivity(
                                            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                                .putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)
                                        )
                                    }.padding(horizontal = 14.dp),
                                contentAlignment = Alignment.Center
                            ) { Text("去设置", fontSize = 15.sp, color = c.orange) }
                        }
                    }
                }

                // Example card — code panel shows the truncated key only; copy/test use the full token.
                CardBox {
                    Text("使用示例", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = c.text)
                    Spacer(Modifier.height(14.dp))
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.codePanel)
                            .pressClickable(
                                enabled = tokenError.isNotEmpty() || (token.isNotEmpty() && key.isEmpty() && !registering),
                                disabledAlpha = 1f
                            ) { if (tokenError.isNotEmpty() || token.isEmpty()) retry() else onRegister(current, "") { } }
                            .padding(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 14.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "bash", fontSize = 10.sp, fontWeight = FontWeight.Medium,
                                fontFamily = FontFamily.Monospace, color = c.secondary,
                                modifier = Modifier.weight(1f)
                            )
                            IosSegmented(listOf("GET", "POST", "JSON"), mode) { m ->
                                if (mode != m) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    mode = m
                                }
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        if (tokenError.isNotEmpty()) {
                            Text(tokenError, fontSize = 13.sp, color = Color(0xFFCF222E), fontWeight = FontWeight.Normal)
                        } else if (token.isEmpty()) {
                            Text(
                                if (fetching) "正在获取 FCM Token…" else "尚未获取 FCM Token，点此重试",
                                fontSize = 12.sp, fontFamily = FontFamily.Monospace, color = c.secondary,
                                modifier = Modifier.pressClickable { retry() }
                            )
                        } else if (key.isEmpty()) {
                            Text(
                                when {
                                    registering -> "正在向 ${current.host} 注册设备…"
                                    registerError.isNotEmpty() -> "$registerError，点此重试"
                                    else -> "设备尚未注册到该服务器，点此注册"
                                },
                                fontSize = 13.sp,
                                color = if (registerError.isNotEmpty() && !registering) Color(0xFFCF222E) else c.secondary
                            )
                        } else {
                            AnimatedContent(
                                targetState = mode,
                                transitionSpec = { fadeIn() togetherWith fadeOut() },
                                label = "exampleMode"
                            ) { m ->
                                Text(
                                    highlightedCommand(displayCommand(m, base, displayKey)),
                                    fontSize = 12.sp, fontWeight = FontWeight.Normal,
                                    fontFamily = FontFamily.Monospace, color = c.text, lineHeight = 17.sp,
                                    maxLines = 3, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        var menu by remember { mutableStateOf(false) }
                        Row(
                            Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(18.dp))
                                .background(c.button).border(0.5.dp, c.border, RoundedCornerShape(18.dp)),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "复制", fontSize = 15.sp, fontWeight = FontWeight.Normal, color = c.text,
                                modifier = Modifier.weight(1f)
                                    .pressClickable(enabled = key.isNotEmpty(), pressedAlpha = 0.50f) {
                                        copyText(ctx, "command", exampleCommand(mode, base, key))
                                    }
                                    .padding(start = 14.dp, top = 12.dp, bottom = 12.dp)
                            )
                            Box(Modifier.width(1.dp).height(24.dp).background(c.divider))
                            Box(
                                Modifier.width(42.dp).fillMaxHeight()
                                    .pressClickable(enabled = key.isNotEmpty()) { menu = true },
                                contentAlignment = Alignment.Center
                            ) {
                                Image(
                                    painterResource(R.drawable.ic_chevron_down), "更多复制选项",
                                    Modifier.size(18.dp), colorFilter = ColorFilter.tint(c.text)
                                )
                                DropdownMenu(menu, { menu = false }) {
                                    // Same items as iOS HomeViewController.copy menu.
                                    DropdownMenuItem(
                                        text = { Text("复制地址和Key") },
                                        onClick = { menu = false; copyText(ctx, "url", current.addressWithKey) })
                                    DropdownMenuItem(
                                        text = { Text("复制Key") },
                                        onClick = { menu = false; copyText(ctx, "key", key) })
                                }
                            }
                        }
                        Row(
                            Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(18.dp))
                                .background(c.button).border(0.5.dp, c.border, RoundedCornerShape(18.dp))
                                .pressClickable(enabled = key.isNotEmpty()) {
                                    testResult = "正在发送…"
                                    val m = mode
                                    thread {
                                        val r = try {
                                            val code: Int
                                            val bodyText: String
                                            sendExample(m, base, key).let { code = it.first; bodyText = it.second }
                                            val msg = try { org.json.JSONObject(bodyText).optString("message") }
                                                catch (_: Exception) { "" }.ifBlank { bodyText.take(120) }
                                            val note = if (isOfficial)
                                                "（注：api.day.app 仅支持 APNs，FCM 需自建服务端）" else ""
                                            "服务器响应 $code：${redactToken(msg, token)}$note"
                                        } catch (e: Exception) { "发送失败：${redactToken(e.message ?: "", token)}" }
                                        Handler(Looper.getMainLooper()).post { testResult = r }
                                    }
                                }.padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "发送测试", fontSize = 15.sp, fontWeight = FontWeight.Normal,
                                color = c.text, modifier = Modifier.weight(1f)
                            )
                            ResIcon(R.drawable.ic_send, null, Modifier.size(18.dp), c.text)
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
                        Triple("服务器列表", R.drawable.ic_dns, c.accentBlue to Color(0xFF2196F3)),
                        Triple("加密设置", R.drawable.ic_key, c.accentTeal to Color(0xFF0097A7)),
                        Triple("自定义铃声", R.drawable.ic_speaker, c.accentOrange to Color(0xFFEF7D1A))
                    )
                    val targets = listOf("servers", "encryption", "ringtone")
                    rows.forEachIndexed { i, (label, icon, colors) ->
                        Row(
                            Modifier.fillMaxWidth().height(44.dp)
                                .pressClickable(pressedAlpha = 0.64f) { subPage = targets[i] },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                Modifier.size(32.dp).clip(RoundedCornerShape(8.dp)).background(colors.first),
                                contentAlignment = Alignment.Center
                            ) {
                                ResIcon(
                                    icon, label,
                                    Modifier.size(18.dp).then(
                                        // Key icon stands vertical (bow up, shaft down).
                                        if (icon == R.drawable.ic_key)
                                            Modifier.graphicsLayer { rotationZ = 90f } else Modifier
                                    ),
                                    colors.second
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Text(
                                label, fontSize = 17.sp, fontWeight = FontWeight.Normal,
                                color = c.text, modifier = Modifier.weight(1f)
                            )
                            ResIcon(R.drawable.ic_chevron_right, null, Modifier.size(16.dp), c.greyBase)
                        }
                        if (i < rows.lastIndex) {
                            Spacer(Modifier.height(4.dp))
                            Box(Modifier.padding(start = 44.dp).fillMaxWidth().height(0.75.dp).background(c.divider))
                            Spacer(Modifier.height(4.dp))
                        }
                    }
                }

                // Documents card
                CardBox {
                    Text("文档与示例", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = c.text)
                    Spacer(Modifier.height(6.dp))
                    Text("查看推送参数和常见问题", fontSize = 15.sp, fontWeight = FontWeight.Normal, color = c.secondary)
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        DocButton("推送参数", R.drawable.ic_book_outline, Modifier.weight(1f)) {
                            openUrl(ctx, "https://bark.day.app/#/tutorial")
                        }
                        DocButton("常见问题", R.drawable.ic_help_outline, Modifier.weight(1f)) {
                            openUrl(ctx, "https://github.com/Finb/Bark")
                        }
                    }
                }
            }
        IosNavBar(
            current.displayName, collapseFraction(scrollState.value.toFloat()),
            trailing = {
                Box(
                    Modifier.size(36.dp).clip(CircleShape).background(c.card)
                        .border(0.5.dp, c.border, CircleShape)
                        .pressClickable { showAddServer = true },
                    contentAlignment = Alignment.Center
                ) { ResIcon(R.drawable.ic_add, "添加私有服务器", Modifier.size(20.dp), c.text) }
            }
        )
    }
        }
    ) { p ->
        when (p) {
            "servers" -> ServersPage(servers, current.id, onServersChange, onRegister) { subPage = null }
            "encryption" -> EncryptionPage { subPage = null }
            else -> RingtonePage { subPage = null }
        }
    }
}

@Composable
fun DocButton(label: String, icon: Int, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val c = LocalBark.current
    Row(
        modifier.height(44.dp).clip(RoundedCornerShape(18.dp)).background(c.button)
            .border(0.5.dp, c.border, RoundedCornerShape(18.dp))
            .pressClickable { onClick() }.padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, fontSize = 15.sp, fontWeight = FontWeight.Normal, color = c.text, modifier = Modifier.weight(1f))
        ResIcon(icon, label, Modifier.size(18.dp), c.text)
    }
}

@Composable
fun AddServerDialog(onDismiss: () -> Unit, onAdd: (String) -> Unit) {
    var input by remember { mutableStateOf("") }
    IosInputDialog(
        title = "添加私有服务器",
        message = "输入自建 bark-server 地址。官方 api.day.app 仅支持 APNs，FCM 需自建服务端。",
        value = input, placeholder = "https://bark.example.com",
        onValueChange = { input = it }, onDismiss = onDismiss,
        onConfirm = { onAdd(input) }
    )
}

/**
 * Real-UI preview rendered by the Roborazzi screenshot test in CI:
 * fake (truncated-on-display) token + notification permission granted, 412dp wide.
 */
@Composable
fun BarkHomePreview() {
    val c = LocalBark.current
    Box(Modifier.size(412.dp, 893.dp).background(c.background)) {
        HomePage(
            token = "dXk9FakeTokenPart1:APA91bFakeTokenPart2_abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789-_fakeTokenPart3xyz",
            tokenError = "", fetching = false, retry = {},
            servers = listOf(BarkServer("preview", ServerStore.DEFAULT_SERVER, "NGrAbCdEfGhJkLmNoPqRsT")),
            previewGranted = true
        )
        FloatingTabBar(0, {}, Modifier.align(Alignment.BottomCenter))
    }
}
