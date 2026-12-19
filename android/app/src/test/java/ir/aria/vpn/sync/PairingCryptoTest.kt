package ir.aria.vpn.sync

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.StandardCharsets

class PairingCryptoTest {
    @Test
    fun bothPeersDeriveSameKeyAndExchangePayload() {
        val tv = PairingCrypto.createEphemeralKeyPair()
        val mobile = PairingCrypto.createEphemeralKeyPair()
        val pairingId = "9b6d3c0a-16f0-4e6b-9e50-123456789abc"
        val tvKey = PairingCrypto.deriveAesKey(tv.privateKey, mobile.publicKey, pairingId)
        val mobileKey = PairingCrypto.deriveAesKey(mobile.privateKey, tv.publicKey, pairingId)

        try {
            assertArrayEquals(tvKey, mobileKey)
            assertEquals(
                PairingCrypto.confirmationCode(tvKey),
                PairingCrypto.confirmationCode(mobileKey)
            )

            val plain = """{"schema_version":1,"servers":[]}""".toByteArray(StandardCharsets.UTF_8)
            val encrypted = PairingCrypto.encrypt(plain, tvKey, pairingId)
            val decrypted = PairingCrypto.decrypt(encrypted, mobileKey, pairingId)
            assertArrayEquals(plain, decrypted)
            PairingCrypto.clearKey(decrypted)
        } finally {
            PairingCrypto.clearKey(tvKey)
            PairingCrypto.clearKey(mobileKey)
            tv.destroy()
            mobile.destroy()
        }
    }

    @Test
    fun decryptSupportsLargeSyncPayloads() {
        val sender = PairingCrypto.createEphemeralKeyPair()
        val receiver = PairingCrypto.createEphemeralKeyPair()
        val senderKey = PairingCrypto.deriveAesKey(sender.privateKey, receiver.publicKey, "large-payload")
        val receiverKey = PairingCrypto.deriveAesKey(receiver.privateKey, sender.publicKey, "large-payload")
        val plain = ByteArray(12_000) { (it % 251).toByte() }
        try {
            val encrypted = PairingCrypto.encrypt(plain, senderKey, "large-payload")
            assertTrue(encrypted.ciphertext.length > 4096)
            val decrypted = PairingCrypto.decrypt(encrypted, receiverKey, "large-payload")
            assertArrayEquals(plain, decrypted)
            PairingCrypto.clearKey(decrypted)
        } finally {
            PairingCrypto.clearKey(senderKey)
            PairingCrypto.clearKey(receiverKey)
            sender.destroy()
            receiver.destroy()
        }
    }

    @Test
    fun wrongPairingIdCannotDecryptPayload() {
        val sender = PairingCrypto.createEphemeralKeyPair()
        val receiver = PairingCrypto.createEphemeralKeyPair()
        val senderKey = PairingCrypto.deriveAesKey(sender.privateKey, receiver.publicKey, "pairing-a")
        val receiverKey = PairingCrypto.deriveAesKey(receiver.privateKey, sender.publicKey, "pairing-a")
        try {
            val encrypted = PairingCrypto.encrypt(byteArrayOf(1, 2, 3), senderKey, "pairing-a")
            val wrongKey = PairingCrypto.deriveAesKey(receiver.privateKey, sender.publicKey, "pairing-b")
            try {
                assertNotEquals(
                    PairingCrypto.confirmationCode(senderKey),
                    PairingCrypto.confirmationCode(wrongKey)
                )
            } finally {
                PairingCrypto.clearKey(wrongKey)
            }
            try {
                PairingCrypto.decrypt(encrypted, receiverKey, "pairing-b")
                throw AssertionError("Decryption should fail when the pairing id differs")
            } catch (_: Exception) {
                // Expected: AES-GCM authentication fails for a different AAD.
            }
        } finally {
            PairingCrypto.clearKey(senderKey)
            PairingCrypto.clearKey(receiverKey)
            sender.destroy()
            receiver.destroy()
        }
    }
}
