package cz.reallyfast

import android.annotation.SuppressLint
import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

// 12 slov k zalohy se vytvori jednou; v telefonu zustavaji zasifrovana klicem z Android Keystore, aby slo kazdou dalsi
// zalohu zamknout stejnym papirkem. Aplikace nema zapnutou systemovou zalohu, takze telefon neopousteji.

internal object WordsVault {
    private const val PREFS = "backup_words"
    private const val VALUE = "v"
    private const val ALIAS = "fazt_backup_words"

    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(ALIAS, null) as SecretKey?)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build(),
        )
        return generator.generateKey()
    }

    fun has(c: Context): Boolean = load(c) != null

    // Vysledek zapisu je potreba hned (navratova hodnota), proto commit a ne apply.
    @SuppressLint("ApplySharedPref")
    fun save(c: Context, entropy: ByteArray): Boolean = try {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val data = cipher.iv + cipher.doFinal(entropy)
        prefs(c).edit().putString(VALUE, Base64.getEncoder().encodeToString(data)).commit()
    } catch (_: Throwable) {
        false
    }

    fun load(c: Context): ByteArray? = try {
        prefs(c).getString(VALUE, null)?.let {
            val data = Base64.getDecoder().decode(it)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, data, 0, 12))
            cipher.doFinal(data, 12, data.size - 12)
        }
    } catch (_: Throwable) {
        null
    }
}
