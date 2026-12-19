package ir.aria.vpn.sync

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONObject
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class PairingSettings(
    val workerUrl: String,
    val portalUrl: String,
    val deviceToken: String
)

/** Stores the device bearer token encrypted with a non-exportable Android Keystore key. */
class EncryptedPairingStore(context: Context) {
    private val file = File(context.applicationContext.noBackupFilesDir, "aria-pairing.enc")
    private val alias = "aria.pairing.settings.v1"

    @Synchronized
    fun load(): PairingSettings? {
        if (!file.exists()) return null
        return try {
            val packed = JSONObject(file.readText(Charsets.UTF_8))
            val iv = Base64.decode(packed.getString("iv"), Base64.NO_WRAP)
            val encrypted = Base64.decode(packed.getString("data"), Base64.NO_WRAP)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv))
            val value = JSONObject(String(cipher.doFinal(encrypted), Charsets.UTF_8))
            PairingSettings(
                workerUrl = value.optString("workerUrl"),
                portalUrl = value.optString("portalUrl"),
                deviceToken = value.optString("deviceToken")
            )
        } catch (_: Exception) {
            null
        }
    }

    @Synchronized
    fun save(settings: PairingSettings) {
        val plain = JSONObject()
            .put("workerUrl", settings.workerUrl)
            .put("portalUrl", settings.portalUrl)
            .put("deviceToken", settings.deviceToken)
            .toString()
            .toByteArray(Charsets.UTF_8)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val encrypted = cipher.doFinal(plain)
        plain.fill(0)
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

    private fun key(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keyStore.getKey(alias, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                alias,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return generator.generateKey()
    }
}
