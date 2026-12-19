package ir.aria.vpn.sync

import org.bouncycastle.crypto.digests.SHA256Digest
import org.bouncycastle.crypto.generators.HKDFBytesGenerator
import org.bouncycastle.crypto.params.HKDFParameters
import org.bouncycastle.math.ec.rfc7748.X25519
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Arrays
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Client-side primitives for Sync Protocol v1.
 *
 * Private keys and derived AES keys are memory-only. Callers must clear key
 * material with clearKey() and destroy ephemeral key pairs after the session.
 * Never log any method argument or returned ciphertext/plaintext.
 */
object PairingCrypto {
    private val random = SecureRandom()
    private val info = "aria-vpn-sync-v1".toByteArray(StandardCharsets.UTF_8)
    private val fingerprintInfo = "aria-vpn-confirm-v1".toByteArray(StandardCharsets.UTF_8)

    data class EphemeralKeyPair(
        val privateKey: ByteArray,
        val publicKey: String
    ) {
        fun destroy() = clearKey(privateKey)
    }

    data class EncryptedPayload(
        val ciphertext: String,
        val nonce: String
    )

    fun createEphemeralKeyPair(): EphemeralKeyPair {
        val privateKey = ByteArray(32)
        val publicKey = ByteArray(32)
        X25519.generatePrivateKey(random, privateKey)
        X25519.generatePublicKey(privateKey, 0, publicKey, 0)
        val encodedPublicKey = encode(publicKey)
        clearKey(publicKey)
        return EphemeralKeyPair(privateKey, encodedPublicKey)
    }

    fun deriveAesKey(
        privateKey: ByteArray,
        peerPublicKey: String,
        pairingId: String
    ): ByteArray {
        require(privateKey.size == 32) { "Invalid private key" }
        require(pairingId.isNotBlank() && pairingId.length <= 64) { "Invalid pairing id" }
        val peerBytes = decode(peerPublicKey)
        require(peerBytes.size == 32) { "Invalid peer public key" }

        val sharedSecret = ByteArray(32)
        val aesKey = ByteArray(32)
        try {
            check(X25519.calculateAgreement(privateKey, 0, peerBytes, 0, sharedSecret, 0)) {
                "Invalid X25519 peer key"
            }
            val hkdf = HKDFBytesGenerator(SHA256Digest())
            hkdf.init(
                HKDFParameters(
                    sharedSecret,
                    pairingId.toByteArray(StandardCharsets.UTF_8),
                    info
                )
            )
            hkdf.generateBytes(aesKey, 0, aesKey.size)
        } catch (error: Exception) {
            clearKey(aesKey)
            throw error
        } finally {
            clearKey(sharedSecret)
            clearKey(peerBytes)
        }
        return aesKey
    }

    fun confirmationCode(aesKey: ByteArray): String {
        require(aesKey.size == 32) { "Invalid AES key" }
        val input = aesKey + fingerprintInfo
        val digest = MessageDigest.getInstance("SHA-256").digest(input)
        clearKey(input)
        val value = ((digest[0].toLong() and 0xff) shl 24) or
            ((digest[1].toLong() and 0xff) shl 16) or
            ((digest[2].toLong() and 0xff) shl 8) or
            (digest[3].toLong() and 0xff)
        clearKey(digest)
        return (value % 100_000_000L).toString().padStart(8, '0')
    }

    fun encrypt(
        plaintext: ByteArray,
        aesKey: ByteArray,
        pairingId: String
    ): EncryptedPayload {
        require(aesKey.size == 32) { "Invalid AES key" }
        val nonce = ByteArray(12).also { random.nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(aesKey, "AES"), GCMParameterSpec(128, nonce))
        cipher.updateAAD(aad(pairingId))
        val ciphertext = cipher.doFinal(plaintext)
        return EncryptedPayload(encode(ciphertext), encode(nonce))
    }

    fun decrypt(
        payload: EncryptedPayload,
        aesKey: ByteArray,
        pairingId: String
    ): ByteArray {
        require(aesKey.size == 32) { "Invalid AES key" }
        val nonce = decode(payload.nonce, 64)
        val ciphertext = decode(payload.ciphertext, 1_000_000)
        require(nonce.size == 12) { "Invalid GCM nonce" }
        require(ciphertext.size >= 16) { "Invalid GCM ciphertext" }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(aesKey, "AES"), GCMParameterSpec(128, nonce))
        cipher.updateAAD(aad(pairingId))
        return try {
            cipher.doFinal(ciphertext)
        } finally {
            clearKey(nonce)
            clearKey(ciphertext)
        }
    }

    fun clearKey(key: ByteArray) {
        Arrays.fill(key, 0)
    }

    private fun aad(pairingId: String): ByteArray {
        require(pairingId.isNotBlank() && pairingId.length <= 64) { "Invalid pairing id" }
        return "aria-vpn-sync-v1|$pairingId|1".toByteArray(StandardCharsets.UTF_8)
    }

    private fun encode(value: ByteArray): String =
        Base64.getUrlEncoder().withoutPadding().encodeToString(value)

    private fun decode(value: String, maxLength: Int = 4096): ByteArray {
        require(value.length <= maxLength && value.matches(Regex("[A-Za-z0-9_-]+"))) {
            "Invalid Base64URL value"
        }
        return Base64.getUrlDecoder().decode(value)
    }
}
