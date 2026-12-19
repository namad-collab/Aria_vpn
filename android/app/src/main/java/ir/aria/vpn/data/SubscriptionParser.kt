package ir.aria.vpn.data

import android.util.Base64
import org.json.JSONObject
import java.net.URI
import java.nio.charset.StandardCharsets
import java.security.MessageDigest

/**
 * Parses common share-link subscriptions into displayable profiles.
 * It does not connect to any server and does not validate credentials.
 */
object SubscriptionParser {
    fun parse(input: String, source: String = "subscription"): List<ServerConfig> {
        val decoded = decodeSubscription(input.trim())
        return decoded.lineSequence()
            .map(String::trim)
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .mapNotNull { parseLink(it, source) }
            .distinctBy { it.id }
            .toList()
    }

    fun parseLink(link: String, source: String = "manual"): ServerConfig? {
        val scheme = link.substringBefore("://", "").lowercase()
        val protocol = ServerProtocol.fromScheme(scheme)
        if (protocol == ServerProtocol.UNKNOWN) return null

        return try {
            if (protocol == ServerProtocol.VMESS) {
                parseVmess(link, source)
            } else {
                parseUri(link, protocol, source)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun parseVmess(link: String, source: String): ServerConfig? {
        val encoded = link.substringAfter("://", "")
        val json = JSONObject(decodeBase64(encoded))
        val host = json.optString("add").trim()
        val port = json.optString("port").toIntOrNull() ?: json.optInt("port")
        if (host.isBlank() || port !in 1..65535) return null
        val name = json.optString("ps").ifBlank { host }
        return ServerConfig(
            id = stableId(link),
            name = name,
            protocol = ServerProtocol.VMESS,
            host = host,
            port = port,
            connectionUri = link,
            source = source
        )
    }

    private fun parseUri(link: String, protocol: ServerProtocol, source: String): ServerConfig? {
        val uri = URI(link)
        val host = uri.host?.takeIf { it.isNotBlank() } ?: return null
        val port = uri.port.takeIf { it in 1..65535 } ?: return null
        val fragment = uri.rawFragment
            ?.let { decodeComponent(it) }
            ?.takeIf { it.isNotBlank() }
        val name = fragment ?: host
        return ServerConfig(
            id = stableId(link),
            name = name,
            protocol = protocol,
            host = host,
            port = port,
            connectionUri = link,
            source = source
        )
    }

    private fun decodeSubscription(value: String): String {
        if (value.contains("://")) return value
        val compact = value.filterNot(Char::isWhitespace)
        return try {
            decodeBase64(compact).takeIf { it.contains("://") || it.contains("\n") } ?: value
        } catch (_: Exception) {
            value
        }
    }

    private fun decodeBase64(value: String): String {
        val normalized = value.trim()
            .replace('-', '+')
            .replace('_', '/')
            .let { it + "=".repeat((4 - it.length % 4) % 4) }
        return String(Base64.decode(normalized, Base64.DEFAULT), StandardCharsets.UTF_8)
    }

    private fun decodeComponent(value: String): String =
        java.net.URLDecoder.decode(value, StandardCharsets.UTF_8.name())

    private fun stableId(value: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(value.toByteArray(StandardCharsets.UTF_8))
            .take(12)
            .joinToString("") { "%02x".format(it) }
}
