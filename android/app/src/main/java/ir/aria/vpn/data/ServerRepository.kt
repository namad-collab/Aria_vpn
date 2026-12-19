package ir.aria.vpn.data

import android.content.Context
import androidx.annotation.WorkerThread

/**
 * Coordinates parsing and encrypted persistence. Call these methods off the
 * main thread because disk I/O and cryptographic operations are synchronous.
 */
class ServerRepository(context: Context) {
    private val store = EncryptedServerStore(context.applicationContext)

    @WorkerThread
    fun getServers(): List<ServerConfig> = store.load()

    @WorkerThread
    fun importSubscription(text: String, source: String = "subscription"): List<ServerConfig> {
        val imported = SubscriptionParser.parse(text, source)
        if (imported.isEmpty()) return store.load()

        val merged = (store.load() + imported).distinctBy { it.id }
        store.save(merged)
        return merged
    }

    @WorkerThread
    fun importSubscriptionUrl(url: String): List<ServerConfig> =
        importSubscription(SubscriptionFetcher.fetch(url), source = "https")

    /** Replace the previous HTTPS subscription entries, preserving other profiles. */
    @WorkerThread
    fun refreshSubscriptionUrl(url: String): List<ServerConfig> {
        val imported = SubscriptionParser.parse(SubscriptionFetcher.fetch(url), source = "https")
        require(imported.isNotEmpty()) { "No supported profiles were found in this subscription." }
        val retained = store.load().filterNot { it.source == "https" }
        val updated = (retained + imported).distinctBy { it.id }
        store.save(updated)
        return updated
    }

    @WorkerThread
    fun addShareLink(link: String): List<ServerConfig> {
        val profile = SubscriptionParser.parseLink(link)
            ?: throw IllegalArgumentException("Unsupported or invalid server link")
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
}
