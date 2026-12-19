package ir.aria.vpn.data

import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URL
import java.nio.charset.StandardCharsets

/**
 * Downloads a subscription over HTTPS with conservative limits.
 * The returned content is parsed locally; credentials are never logged.
 */
object SubscriptionFetcher {
    private const val MAX_BYTES = 1_048_576
    private const val CONNECT_TIMEOUT_MS = 10_000
    private const val READ_TIMEOUT_MS = 15_000
    private const val MAX_REDIRECTS = 3

    fun fetch(rawUrl: String): String {
        var current = URL(rawUrl.trim())
        repeat(MAX_REDIRECTS + 1) { redirectCount ->
            validateUrl(current)
            val connection = (current.openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                requestMethod = "GET"
                setRequestProperty("Accept", "text/plain, application/octet-stream, */*")
                setRequestProperty("User-Agent", "AriaVPN-AndroidTV")
            }
            try {
                val status = connection.responseCode
                if (status in 300..399) {
                    if (redirectCount == MAX_REDIRECTS) {
                        throw IllegalArgumentException("Too many subscription redirects")
                    }
                    val location = connection.getHeaderField("Location")
                        ?: throw IllegalArgumentException("Missing redirect location")
                    current = URL(current, location)
                    return@repeat
                }
                if (status !in 200..299) {
                    throw IllegalStateException("Subscription server returned HTTP $status")
                }
                val declaredLength = connection.contentLengthLong
                if (declaredLength > MAX_BYTES) {
                    throw IllegalArgumentException("Subscription is too large")
                }
                val output = ByteArrayOutputStream()
                connection.inputStream.use { input ->
                    val buffer = ByteArray(8192)
                    var total = 0
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        total += count
                        if (total > MAX_BYTES) {
                            throw IllegalArgumentException("Subscription is too large")
                        }
                        output.write(buffer, 0, count)
                    }
                }
                return output.toString(StandardCharsets.UTF_8.name())
            } finally {
                connection.disconnect()
            }
        }
        throw IllegalStateException("Unable to fetch subscription")
    }

    private fun validateUrl(url: URL) {
        require(url.protocol.equals("https", ignoreCase = true)) {
            "Only HTTPS subscription URLs are supported"
        }
        require(url.userInfo == null && url.host.isNotBlank()) { "Invalid subscription URL" }
        val addresses = InetAddress.getAllByName(url.host)
        require(addresses.isNotEmpty() && addresses.none {
            it.isAnyLocalAddress || it.isLoopbackAddress || it.isLinkLocalAddress ||
                it.isSiteLocalAddress || it.isMulticastAddress
        }) { "Subscription host is not publicly routable" }
    }
}
