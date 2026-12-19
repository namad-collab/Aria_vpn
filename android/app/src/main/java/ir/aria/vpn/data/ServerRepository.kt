package ir.aria.vpn.data

import android.content.Context
import androidx.annotation.WorkerThread
import java.security.MessageDigest

/**
 * Coordinates parsing and encrypted persistence. Call these methods off the
 * main thread because disk I/O and cryptographic operations are synchronous.
 */
class ServerRepository(context: Context) {
    private val appContext = context.applicationContext
    private val store = EncryptedServerStore(appContext)
    private val historyStore = EncryptedConnectionHistoryStore(appContext)
    private val preferences = appContext.getSharedPreferences("aria_subscription", Context.MODE_PRIVATE)

    @WorkerThread
    fun getServers(): List<ServerConfig> = store.load()

    @WorkerThread
    fun getConnectionHistory(): List<ConnectionHistoryEntry> = historyStore.load()

    /** Save the original input separately from the active server list. */
    @WorkerThread
    fun rememberConnectionInput(input: String): List<ConnectionHistoryEntry> {
        val normalized = input.trim()
        require(normalized.isNotBlank()) { "ورودی خالی است." }
        val parsed = SubscriptionParser.parse(normalized)
        val label = when {
            normalized.startsWith("https://", ignoreCase = true) -> "اشتراک · " + normalized.substringAfter("://").take(42)
            parsed.size == 1 -> parsed.first().name
            parsed.isNotEmpty() -> "مجموعه کانفیگ · " + parsed.size + " مورد"
            else -> normalized.substringBefore("?").take(48)
        }
        val entry = ConnectionHistoryEntry(
            id = EncryptedConnectionHistoryStore.stableId(normalized),
            label = label,
            input = normalized,
            kind = if (normalized.startsWith("https://", ignoreCase = true)) "subscription" else "config",
            addedAtEpochMs = System.currentTimeMillis()
        )
        val updated = (listOf(entry) + historyStore.load().filterNot { it.id == entry.id }).take(MAX_HISTORY_ENTRIES)
        historyStore.save(updated)
        return updated
    }

    @WorkerThread
    fun removeConnectionHistory(id: String): List<ConnectionHistoryEntry> {
        val updated = historyStore.load().filterNot { it.id == id }
        historyStore.save(updated)
        return updated
    }
    fun savedSubscriptionUrl(): String = preferences.getString(KEY_SUBSCRIPTION_URL, "").orEmpty()

    @WorkerThread
    fun importSubscription(text: String, source: String = "subscription"): List<ServerConfig> {
        val imported = SubscriptionParser.parse(text, source)
        require(imported.isNotEmpty()) {
            "هیچ لینک پشتیبانی‌شده‌ای پیدا نشد؛ فرمت لینک یا محتوای اشتراک را بررسی کنید."
        }
        val merged = (store.load() + imported).distinctBy { it.id }
        store.save(merged)
        return merged
    }

    @WorkerThread
    fun importSubscriptionUrl(url: String): List<ServerConfig> {
        val normalized = validateSubscriptionUrl(url)
        val source = sourceForUrl(normalized)
        val imported = SubscriptionParser.parse(SubscriptionFetcher.fetch(normalized), source)
        require(imported.isNotEmpty()) {
            "اشتراک دریافت شد اما هیچ پروفایل پشتیبانی‌شده‌ای داخل آن نبود."
        }
        val existing = store.load()
        val updated = (existing + imported).distinctBy { it.id }
        store.save(updated)
        preferences.edit().putString(KEY_SUBSCRIPTION_URL, normalized).apply()
        return updated
    }

    /** Refresh only this URL's profiles. Other subscriptions and manual profiles remain intact. */
    @WorkerThread
    fun refreshSubscriptionUrl(url: String = savedSubscriptionUrl()): List<ServerConfig> {
        val normalized = validateSubscriptionUrl(url)
        val source = sourceForUrl(normalized)
        val imported = SubscriptionParser.parse(SubscriptionFetcher.fetch(normalized), source)
        require(imported.isNotEmpty()) {
            "اشتراک دریافت شد اما هیچ پروفایل پشتیبانی‌شده‌ای داخل آن نبود؛ فهرست قبلی حفظ شد."
        }
        val retained = store.load().filterNot {
            it.source == source || it.source == "https"
        }
        val updated = (retained + imported).distinctBy { it.id }
        store.save(updated)
        preferences.edit().putString(KEY_SUBSCRIPTION_URL, normalized).apply()
        return updated
    }

    @WorkerThread
    fun importShareLinks(text: String): List<ServerConfig> =
        importSubscription(text, source = "manual")

    @WorkerThread
    fun addShareLink(link: String): List<ServerConfig> {
        val profile = SubscriptionParser.parseLink(link)
            ?: throw IllegalArgumentException("لینک سرور پشتیبانی نمی‌شود یا ساختار آن معتبر نیست.")
        val merged = (store.load() + profile).distinctBy { it.id }
        store.save(merged)
        return merged
    }

    @WorkerThread
    fun removeServer(id: String): List<ServerConfig> {
        val remaining = store.load().filterNot { it.id == id }
        store.save(remaining)
        return remaining
    }

    @WorkerThread
    fun replaceAll(profiles: List<ServerConfig>) {
        store.save(profiles.distinctBy { it.id })
    }

    private fun validateSubscriptionUrl(value: String): String {
        val normalized = value.trim()
        require(normalized.startsWith("https://", ignoreCase = true)) {
            "برای بروزرسانی خودکار، آدرس اشتراک باید با https:// شروع شود."
        }
        return normalized
    }

    private fun sourceForUrl(url: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(url.toByteArray(Charsets.UTF_8))
            .take(12)
            .joinToString("") { "%02x".format(it) }
        return "subscription:$digest"
    }

    private companion object {
        const val KEY_SUBSCRIPTION_URL = "last_subscription_url"
        const val MAX_HISTORY_ENTRIES = 100
    }
}
