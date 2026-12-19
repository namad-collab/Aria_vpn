package ir.aria.vpn.data

enum class ServerProtocol(val scheme: String) {
    SSH("ssh"),
    VMESS("vmess"),
    VLESS("vless"),
    TROJAN("trojan"),
    SHADOWSOCKS("ss"),
    UNKNOWN("unknown");

    companion object {
        fun fromScheme(value: String): ServerProtocol =
            entries.firstOrNull { it.scheme.equals(value, ignoreCase = true) } ?: UNKNOWN
    }
}

/**
 * A parsed connection profile. connectionUri may contain credentials and must
 * only be persisted through EncryptedServerStore, never in logs or analytics.
 */
data class ServerConfig(
    val id: String,
    val name: String,
    val protocol: ServerProtocol,
    val host: String,
    val port: Int,
    val connectionUri: String,
    val source: String = "manual",
    val addedAtEpochMs: Long = System.currentTimeMillis()
) {
    init {
        require(id.isNotBlank())
        require(host.isNotBlank())
        require(port in 1..65535)
    }
}
