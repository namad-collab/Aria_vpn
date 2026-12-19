package ir.aria.vpn.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Stores profiles in an app-private AES-GCM encrypted file. Connection URIs can
 * contain passwords/UUIDs, so callers must not log profile objects or raw links.
 */
class EncryptedServerStore(context: Context) {
    private val file = File(context.noBackupFilesDir, "aria-servers.enc")
    private val keyAlias = "aria.server.store.v1"

    @Synchronized
    fun load(): List<ServerConfig> {
        if (!file.exists()) return emptyList()
        return try {
            val packed = JSONObject(file.readText(Charsets.UTF_8))
            val iv = Base64.decode(packed.getString("iv"), Base64.NO_WRAP)
            val ciphertext = Base64.decode(packed.getString("data"), Base64.NO_WRAP)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
            decodeProfiles(String(cipher.doFinal(ciphertext), Charsets.UTF_8))
        } catch (_: Exception) {
            // Do not overwrite unreadable data; allow the UI to recover gracefully.
            emptyList()
        }
    }

    @Synchronized
    fun save(profiles: List<ServerConfig>) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val ciphertext = cipher.doFinal(encodeProfiles(profiles).toByteArray(Charsets.UTF_8))
        val packed = JSONObject()
            .put("iv", Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
            .put("data", Base64.encodeToString(ciphertext, Base64.NO_WRAP))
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

    private fun encodeProfiles(profiles: List<ServerConfig>): String {
        val array = JSONArray()
        profiles.forEach { profile ->
            array.put(
                JSONObject()
                    .put("id", profile.id)
                    .put("name", profile.name)
                    .put("protocol", profile.protocol.name)
                    .put("host", profile.host)
                    .put("port", profile.port)
                    .put("uri", profile.connectionUri)
                    .put("source", profile.source)
                    .put("addedAt", profile.addedAtEpochMs)
            )
        }
        return array.toString()
    }

    private fun decodeProfiles(json: String): List<ServerConfig> {
        val array = JSONArray(json)
        return (0 until array.length()).mapNotNull { index ->
            val item = array.optJSONObject(index) ?: return@mapNotNull null
            try {
                ServerConfig(
                    id = item.getString("id"),
                    name = item.getString("name"),
                    protocol = ServerProtocol.valueOf(item.getString("protocol")),
                    host = item.getString("host"),
                    port = item.getInt("port"),
                    connectionUri = item.getString("uri"),
                    source = item.optString("source", "manual"),
                    addedAtEpochMs = item.optLong("addedAt", 0L)
                )
            } catch (_: Exception) {
                null
            }
        }
    }
}
