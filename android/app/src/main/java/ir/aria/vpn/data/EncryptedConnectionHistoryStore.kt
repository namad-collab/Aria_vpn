package ir.aria.vpn.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.KeyStore
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Independent encrypted history of raw subscription URLs and share links.
 * This store is deliberately separate from the active server list.
 */
data class ConnectionHistoryEntry(
    val id: String,
    val label: String,
    val input: String,
    val kind: String,
    val addedAtEpochMs: Long
)

class EncryptedConnectionHistoryStore(context: Context) {
    private val file = File(context.noBackupFilesDir, "aria-connection-history.enc")
    private val keyAlias = "aria.connection.history.v1"

    @Synchronized
    fun load(): List<ConnectionHistoryEntry> {
        if (!file.exists()) return emptyList()
        return runCatching {
            val packed = JSONObject(file.readText(Charsets.UTF_8))
            val iv = Base64.decode(packed.getString("iv"), Base64.NO_WRAP)
            val ciphertext = Base64.decode(packed.getString("data"), Base64.NO_WRAP)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
            decode(String(cipher.doFinal(ciphertext), Charsets.UTF_8))
        }.getOrDefault(emptyList())
    }

    @Synchronized
    fun save(entries: List<ConnectionHistoryEntry>) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val encrypted = cipher.doFinal(encode(entries).toByteArray(Charsets.UTF_8))
        val packed = JSONObject()
            .put("iv", Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
            .put("data", Base64.encodeToString(encrypted, Base64.NO_WRAP))
            .toString()
        val temp = File(file.parentFile, file.name + ".tmp")
        temp.writeText(packed, Charsets.UTF_8)
        if (!temp.renameTo(file)) {
            temp.copyTo(file, overwrite = true)
            temp.delete()
        }
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keyStore.getKey(keyAlias, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                keyAlias,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return generator.generateKey()
    }

    private fun encode(entries: List<ConnectionHistoryEntry>): String {
        val array = JSONArray()
        entries.forEach {
            array.put(
                JSONObject()
                    .put("id", it.id)
                    .put("label", it.label)
                    .put("input", it.input)
                    .put("kind", it.kind)
                    .put("addedAt", it.addedAtEpochMs)
            )
        }
        return array.toString()
    }

    private fun decode(json: String): List<ConnectionHistoryEntry> {
        val array = JSONArray(json)
        return (0 until array.length()).mapNotNull { index ->
            val item = array.optJSONObject(index) ?: return@mapNotNull null
            runCatching {
                ConnectionHistoryEntry(
                    id = item.getString("id"),
                    label = item.getString("label"),
                    input = item.getString("input"),
                    kind = item.getString("kind"),
                    addedAtEpochMs = item.optLong("addedAt", 0L)
                )
            }.getOrNull()
        }
    }

    companion object {
        fun stableId(input: String): String =
            MessageDigest.getInstance("SHA-256")
                .digest(input.trim().toByteArray(Charsets.UTF_8))
                .take(12)
                .joinToString("") { "%02x".format(it) }
    }
}
