package com.vknxworks.homectrl.data.ha

import com.vknxworks.homectrl.data.get
import com.vknxworks.homectrl.data.jo
import com.vknxworks.homectrl.data.list
import com.vknxworks.homectrl.data.long
import com.vknxworks.homectrl.data.parseJson
import com.vknxworks.homectrl.data.str
import com.vknxworks.homectrl.data.with
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import java.net.URLEncoder
import java.security.SecureRandom
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/** Home Assistant's REST API: history, logbook, camera pictures and streams, Assist, the mobile app, signing in. */
object Rest {
    /** Unix seconds → "2026-01-02T03:04:05+00:00". */
    fun iso(unix: Long): String = DateTimeFormatter.ISO_OFFSET_DATE_TIME.format(OffsetDateTime.ofInstant(Instant.ofEpochSecond(unix), ZoneOffset.UTC))

    /** An ISO 8601 time from Home Assistant → Unix seconds (with fractions). */
    fun parseTime(s: String): Double? = runCatching {
        val t = OffsetDateTime.parse(s.replace(' ', 'T'))
        t.toEpochSecond() + t.nano / 1e9
    }.recoverCatching {
        val i = Instant.parse(s)
        i.epochSecond + i.nano / 1e9
    }.getOrNull()

    fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")

    /** The history of [entityId] between [start] and [end] (Unix seconds): (time, state). */
    suspend fun history(s: Session, entityId: String, start: Long, end: Long): List<Pair<Double, String>> {
        val v = s.getJson("api/history/period/${enc(iso(start))}?filter_entity_id=${enc(entityId)}&end_time=${enc(iso(end))}&minimal_response&no_attributes")
        return v[0].list.mapNotNull { e ->
            val t = (e["last_changed"].str ?: e["last_updated"].str)?.let(::parseTime) ?: return@mapNotNull null
            val st = e["state"].str ?: return@mapNotNull null
            t to st
        }
    }

    /** Logbook entries between [start] and [end], newest first; only [entityId]'s when given. */
    suspend fun logbook(s: Session, start: Long, end: Long, entityId: String? = null): List<JsonElement> {
        var path = "api/logbook/${enc(iso(start))}?end_time=${enc(iso(end))}"
        if (entityId != null) path += "&entity=${enc(entityId)}"
        return s.getJson(path).list.reversed()
    }

    suspend fun cameraImage(s: Session, entityId: String): ByteArray = s.getBytes("api/camera_proxy/$entityId")

    /** A picture on the server (entity_picture, media artwork), by its path. Never sent elsewhere with the token. */
    suspend fun picture(s: Session, path: String): ByteArray {
        if (path.startsWith("http://") || path.startsWith("https://")) return publicPicture(path)
        return s.getBytes(path)
    }

    /** A picture on another site (a dashboard's image): fetched without the sign-in. */
    suspend fun publicPicture(url: String): ByteArray {
        val c = httpClient(null, 20)
        return kotlinx.coroutines.withContext(Dispatchers.IO) {
            try {
                c.newCall(okhttp3.Request.Builder().url(url).build()).await().use {
                    if (!it.isSuccessful) throw ApiError.Status(it.code, null)
                    it.bytesAtMost(MAX_IMAGE_BYTES)
                }
            } catch (e: ApiError) { throw e } catch (e: Exception) { throw ApiError.from(e) }
        }
    }

    /** The camera's MJPEG stream through Home Assistant, as JPEG frames. */
    fun cameraStream(s: Session, entityId: String): Flow<ByteArray> = flow {
        val r = s.stream("api/camera_proxy_stream/$entityId")
        r.use { resp ->
            val input = resp.body?.byteStream() ?: return@flow
            val buf = java.io.ByteArrayOutputStream()
            val chunk = ByteArray(32768)
            var data = ByteArray(0)
            while (true) {
                val n = input.read(chunk)
                if (n < 0) break
                data += chunk.copyOf(n)
                while (true) {
                    val start = find(data, 0xFF.toByte(), 0xD8.toByte(), 0)
                    if (start < 0) {
                        if (data.size > 2) data = data.copyOfRange(data.size - 1, data.size)
                        break
                    }
                    val end = find(data, 0xFF.toByte(), 0xD9.toByte(), start + 2)
                    if (end < 0) {
                        if (start > 0) data = data.copyOfRange(start, data.size)
                        break
                    }
                    emit(data.copyOfRange(start, end + 2))
                    data = data.copyOfRange(end + 2, data.size)
                }
                if (data.size > MAX_IMAGE_BYTES) break
            }
            buf.close()
        }
    }.flowOn(Dispatchers.IO)

    private fun find(b: ByteArray, x: Byte, y: Byte, from: Int): Int {
        for (i in from until b.size - 1) if (b[i] == x && b[i + 1] == y) return i
        return -1
    }

    /** Assist: one sentence to Home Assistant's conversation agent. Returns (answer, conversation id). */
    suspend fun converse(s: Session, text: String, conversationId: String?, agentId: String?, language: String): Pair<String, String?> {
        var body: JsonElement = jo("text" to text, "language" to language)
        if (conversationId != null) body = body.with("conversation_id", conversationId)
        if (!agentId.isNullOrEmpty()) body = body.with("agent_id", agentId)
        val v = s.postJson("api/conversation/process", body)
        return (v["response"]["speech"]["plain"]["speech"].str.orEmpty()) to v["conversation_id"].str
    }

    /** Registers this phone as a mobile app device (notify target and sensors). */
    suspend fun register(s: Session, appId: String, deviceId: String, deviceName: String, manufacturer: String, model: String, osVersion: String): Registration {
        val body = jo(
            "device_id" to deviceId,
            "app_id" to appId,
            "app_name" to "HomeCtrl",
            "app_version" to "0.1.0",
            "device_name" to deviceName,
            "manufacturer" to manufacturer,
            "model" to model,
            "os_name" to "Android",
            "os_version" to osVersion,
            "supports_encryption" to false,
            "app_data" to mapOf("push_websocket_channel" to true),
        )
        val v = s.postJson("api/mobile_app/registrations", body)
        val webhook = v["webhook_id"].str.orEmpty()
        if (webhook.isEmpty()) throw ApiError.NotHomeAssistant
        return Registration(webhook, v["secret"].str.orEmpty(), v["cloudhook_url"].str.orEmpty(), v["remote_ui_url"].str.orEmpty(), deviceId)
    }

    /** One mobile app webhook message. The server's own webhook address first, then the cloudhook. 410 = device removed. */
    suspend fun webhook(s: Session, reg: Registration, kind: String, data: JsonElement): JsonElement {
        val body = jo("type" to kind, "data" to data)
        val base = s.connect()
        val targets = listOfNotNull(base.resolve("api/webhook/${reg.webhookId}")?.toString(), reg.cloudhookUrl.takeIf { it.isNotEmpty() })
        var last: ApiError = ApiError.Network
        for (u in targets) {
            try {
                val (c, b) = s.postPlain(u, body)
                if (c == 410) throw ApiError.Status(410, null)
                if (c in 200..299) return parseJson(String(b)) ?: JsonNull
                last = ApiError.Status(c, null)
            } catch (e: ApiError) {
                if (e is ApiError.Status && e.code == 410) throw e
                last = e
            }
        }
        throw last
    }

    /** Exchanges the code from the browser sign-in for tokens. */
    suspend fun exchangeCode(s: Session, code: String, clientId: String): Tokens {
        val (c, b) = s.postForm("auth/token", listOf("grant_type" to "authorization_code", "code" to code, "client_id" to clientId))
        val v = parseJson(String(b))
        if (c != 200) throw ApiError.Status(c, v["error_description"].str ?: v["error"].str)
        val t = Tokens(v["access_token"].str.orEmpty(), v["refresh_token"].str.orEmpty(), nowSecs() + (v["expires_in"].long ?: 1800))
        if (t.accessToken.isEmpty()) throw ApiError.NotHomeAssistant
        return t
    }

    /** Signs out: the refresh token is revoked on the server (best effort). */
    suspend fun revoke(s: Session, refreshToken: String) {
        if (refreshToken.isEmpty()) return
        runCatching { s.postForm("auth/revoke", listOf("token" to refreshToken)) }
    }

    /** Checks the token and reads the server's settings (location name, version, units). */
    suspend fun config(s: Session): JsonElement = s.getJson("api/config")

    /** Calendar events between two times (ISO), for one calendar entity. */
    suspend fun calendarEvents(s: Session, entityId: String, start: Long, end: Long): JsonArray =
        s.getJson("api/calendars/$entityId?start=${enc(iso(start))}&end=${enc(iso(end))}") as? JsonArray ?: JsonArray(emptyList())

    fun randomHex(bytes: Int): String = ByteArray(bytes).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
}
