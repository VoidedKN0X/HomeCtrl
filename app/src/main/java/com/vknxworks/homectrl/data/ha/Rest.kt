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
                // Without an answer the server may have it already: not once more through the other address.
                if (e is ApiError.Status && e.code == 410 || e is ApiError.MaybeDone || e is ApiError.ChangeRedirected) throw e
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

    fun randomHex(bytes: Int): String = ByteArray(bytes).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
}
