package ir.aria.vpn.sync

import android.content.Context
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL

data class TvPairingSession(
    val workerUrl: String,
    val portalUrl: String,
    val pairingId: String,
    val code: String,
    val expiresAt: Long,
    val keyPair: PairingCrypto.EphemeralKeyPair
)

data class PairingStatus(
    val claimed: Boolean,
    val mobilePublicKey: String?
)

data class DownloadedSyncPayload(
    val ciphertext: String,
    val nonce: String,
    val schemaVersion: Int
)

class PairingApiClient(context: Context) {
    private val store = EncryptedPairingStore(context)

    fun savedSettings(): PairingSettings =
        store.load() ?: PairingSettings("", "", "")

    fun createSession(workerUrlInput: String, portalUrlInput: String): TvPairingSession {
        val workerUrl = validateBaseUrl(workerUrlInput)
        val portalUrl = validateBaseUrl(portalUrlInput)
        var settings = store.load() ?: PairingSettings(workerUrl, portalUrl, "")
        settings = settings.copy(workerUrl = workerUrl, portalUrl = portalUrl)

        if (settings.deviceToken.isBlank()) {
            val registered = request(
                workerUrl,
                "/v1/devices/register",
                "POST",
                JSONObject().put("display_name", "Aria TV"),
                null
            )
            settings = settings.copy(deviceToken = registered.getString("device_token"))
            store.save(settings)
        } else {
            store.save(settings)
        }

        val keyPair = PairingCrypto.createEphemeralKeyPair()
        try {
            val created = request(
                workerUrl,
                "/v1/pairing/create",
                "POST",
                JSONObject().put("tv_public_key", keyPair.publicKey),
                settings.deviceToken
            )
            return TvPairingSession(
                workerUrl = workerUrl,
                portalUrl = portalUrl,
                pairingId = created.getString("pairing_id"),
                code = created.getString("pairing_code"),
                expiresAt = created.getLong("expires_at"),
                keyPair = keyPair
            )
        } catch (error: Exception) {
            keyPair.destroy()
            throw error
        }
    }

    fun status(session: TvPairingSession): PairingStatus {
        val settings = store.load() ?: throw IllegalStateException("تنظیمات دستگاه پیدا نشد.")
        val result = request(
            session.workerUrl,
            "/v1/pairing/${session.pairingId}/status",
            "GET",
            null,
            settings.deviceToken
        )
        return PairingStatus(
            claimed = result.optBoolean("claimed"),
            mobilePublicKey = result.optString("mobile_public_key").takeIf { it.isNotBlank() && it != "null" }
        )
    }

    fun download(session: TvPairingSession): DownloadedSyncPayload {
        val settings = store.load() ?: throw IllegalStateException("تنظیمات دستگاه پیدا نشد.")
        val result = request(
            session.workerUrl,
            "/v1/sync/download",
            "GET",
            null,
            settings.deviceToken
        )
        return DownloadedSyncPayload(
            ciphertext = result.getString("ciphertext"),
            nonce = result.getString("nonce"),
            schemaVersion = result.getInt("schema_version")
        )
    }

    fun qrUrl(session: TvPairingSession): String =
        session.portalUrl.trimEnd('/') + "/#pairing_id=${session.pairingId}&code=${session.code}"

    private fun validateBaseUrl(value: String): String {
        val uri = try { URI(value.trim()) } catch (_: Exception) {
            throw IllegalArgumentException("نشانی سرویس یا پنل معتبر نیست.")
        }
        require(uri.scheme.equals("https", true) && !uri.host.isNullOrBlank() &&
            uri.userInfo == null && uri.query == null && uri.fragment == null) {
            "نشانی‌ها باید HTTPS و بدون نام کاربری، رمز یا مسیر پارامتردار باشند."
        }
        return value.trim().trimEnd('/')
    }

    private fun request(
        base: String,
        path: String,
        method: String,
        body: JSONObject?,
        token: String?
    ): JSONObject {
        val connection = (URL(base.trimEnd('/') + path).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 12_000
            readTimeout = 12_000
            setRequestProperty("Accept", "application/json")
            if (token != null) setRequestProperty("Authorization", "Bearer $token")
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
        }
        try {
            if (body != null) {
                connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val response = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            val json = try { JSONObject(response) } catch (_: Exception) { JSONObject() }
            if (status !in 200..299) {
                val code = json.optString("error")
                throw IllegalStateException(
                    when (code) {
                        "pairing_invalid_or_expired" -> "کد جفت‌سازی اشتباه است یا اعتبار آن تمام شده."
                        "unauthorized" -> "اعتبار دستگاه رد شد؛ تنظیمات را دوباره بررسی کنید."
                        "pairing_not_found" -> "نشست جفت‌سازی منقضی شده است."
                        "sync_empty" -> "sync_empty"
                        else -> "ارتباط با سرویس ناموفق بود (HTTP $status)."
                    }
                )
            }
            return json
        } finally {
            connection.disconnect()
        }
    }
}
