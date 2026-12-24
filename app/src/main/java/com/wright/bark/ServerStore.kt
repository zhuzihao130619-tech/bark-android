package com.wright.bark

import android.content.Context
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.UUID
import org.json.JSONArray
import org.json.JSONObject

// MIT License — Copyright (c) 2018 Feng (Finb/Bark).
// Port of Bark iOS Common/ServerManager.swift: every server keeps its own
// short device key obtained from POST /register (devicetoken + device_type).

data class BarkServer(
    val id: String,
    val address: String,
    val key: String,
    val name: String? = null
) {
    /** Host (+ optional path) without scheme, e.g. api.day.app */
    val host: String get() = normalizeServer(address)
    val displayName: String get() = name?.takeIf { it.isNotBlank() } ?: host.substringBefore('/')
    val base: String get() = address.trim().trimEnd('/').let {
        if (it.startsWith("http://") || it.startsWith("https://")) it else serverBase(host)
    }
    /** iOS "copyAddressAndKey": https://host/key */
    val addressWithKey: String get() = if (key.isEmpty()) base else "$base/$key"
}

object ServerStore {
    const val DEFAULT_SERVER = "https://api.day.app"
    /** device_type sent to /register. Needs an FCM-capable bark-server. */
    const val DEVICE_TYPE = "android"

    private fun toJson(list: List<BarkServer>) = JSONArray().apply {
        list.forEach { s ->
            put(JSONObject().apply {
                put("id", s.id); put("address", s.address); put("key", s.key)
                if (!s.name.isNullOrBlank()) put("name", s.name)
            })
        }
    }.toString()

    @Synchronized
    fun load(c: Context): List<BarkServer> {
        val p = HistoryStore.prefs(c)
        p.getString("servers_v2", null)?.let { raw ->
            try {
                val arr = JSONArray(raw)
                val list = List(arr.length()) {
                    val o = arr.getJSONObject(it)
                    BarkServer(
                        o.optString("id").ifBlank { UUID.randomUUID().toString() },
                        o.optString("address"), o.optString("key"),
                        o.optString("name").ifBlank { null }
                    )
                }.filter { it.address.isNotBlank() }
                if (list.isNotEmpty()) return list
            } catch (_: Exception) { }
        }
        // Migrate the pre-1.4 plain host list ("servers" / "current_server").
        val legacy = try {
            val arr = JSONArray(p.getString("servers", "[]"))
            List(arr.length()) { arr.getString(it) }
        } catch (_: Exception) { emptyList() }
        val list = legacy.ifEmpty { listOf(DEFAULT_SERVER) }
            .map { BarkServer(UUID.randomUUID().toString(), serverBase(normalizeServer(it)), "") }
        val legacyCurrent = normalizeServer(p.getString("current_server", "") ?: "")
        val cur = list.firstOrNull { it.host == legacyCurrent } ?: list.first()
        p.edit().putString("servers_v2", toJson(list)).putString("current_server_id", cur.id).apply()
        return list
    }

    @Synchronized
    fun save(c: Context, list: List<BarkServer>, currentId: String? = null) {
        val e = HistoryStore.prefs(c).edit().putString("servers_v2", toJson(list))
        if (currentId != null) e.putString("current_server_id", currentId)
        e.apply()
    }

    fun currentId(c: Context): String {
        val list = load(c)
        val id = HistoryStore.prefs(c).getString("current_server_id", null)
        return list.firstOrNull { it.id == id }?.id ?: list.first().id
    }

    /** Keeps an explicit http:// (self-hosted LAN servers); defaults to https://. */
    fun newServer(address: String): BarkServer {
        val a = address.trim().trimEnd('/')
        val full = if (a.startsWith("http://") || a.startsWith("https://")) a else serverBase(normalizeServer(a))
        return BarkServer(UUID.randomUUID().toString(), full, "")
    }

    sealed class RegisterResult {
        data class Ok(val key: String) : RegisterResult()
        data class Fail(val message: String) : RegisterResult()
    }

    /**
     * POST {server}/register (form) like iOS BarkApi.register.
     * [key]: keep / restore an existing key; empty lets the server mint a new one.
     * Blocking: call off the main thread.
     */
    fun register(server: BarkServer, token: String, key: String = server.key): RegisterResult {
        if (token.isBlank()) return RegisterResult.Fail("尚未获取 FCM Token")
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL("${server.base}/register").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 10000; readTimeout = 10000
                doOutput = true
                setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
            }
            val body = buildString {
                append("device_token=").append(URLEncoder.encode(token, "UTF-8"))
                append("&devicetoken=").append(URLEncoder.encode(token, "UTF-8"))
                append("&device_type=").append(DEVICE_TYPE)
                if (key.isNotBlank()) append("&key=").append(URLEncoder.encode(key, "UTF-8"))
            }
            conn.outputStream.use { it.write(body.toByteArray()) }
            val code = conn.responseCode
            val text = try { conn.inputStream.bufferedReader().readText() }
                catch (_: Exception) { conn.errorStream?.bufferedReader()?.readText() ?: "" }
            val json = try { JSONObject(text) } catch (_: Exception) { null }
            val newKey = json?.optJSONObject("data")?.let {
                it.optString("key").ifBlank { it.optString("device_key") }
            }.orEmpty().trim()
            if (code in 200..299 && newKey.isNotEmpty()) RegisterResult.Ok(newKey)
            else {
                val msg = json?.optString("message").orEmpty().ifBlank { text.take(120) }
                val hint = if (msg.contains("invalid device type", true))
                    "（该服务器不支持 Android/FCM，需部署支持 FCM 的 bark-server）" else ""
                RegisterResult.Fail("注册失败 $code：${redactToken(msg, token)}$hint")
            }
        } catch (e: Exception) {
            RegisterResult.Fail("注册失败：${redactToken(e.message ?: e.javaClass.simpleName, token)}")
        } finally { conn?.disconnect() }
    }

    /** Re-register every server with a (new) token, keeping their keys. Blocking. */
    fun registerAll(c: Context, token: String) {
        val list = load(c)
        val updated = list.map { s ->
            when (val r = register(s, token)) {
                is RegisterResult.Ok -> s.copy(key = r.key)
                is RegisterResult.Fail -> s
            }
        }
        save(c, updated)
    }

    /** GET {server}/ping → true when the server answers 200. Blocking. */
    fun ping(server: BarkServer): Boolean {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL("${server.base}/ping").openConnection() as HttpURLConnection).apply {
                connectTimeout = 5000; readTimeout = 5000
            }
            conn.responseCode == 200
        } catch (_: Exception) { false } finally { conn?.disconnect() }
    }
}
