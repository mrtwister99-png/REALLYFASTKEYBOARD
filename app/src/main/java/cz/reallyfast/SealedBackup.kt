package cz.reallyfast

import org.json.JSONArray
import org.json.JSONObject
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Sifrovani citlivych casti zalohy: makra, pripnute polozky schranky, osobni slovnik (vcetne oprav) a zaznam tahu.
 * Zbytek zalohy (nastaveni, hlasove povely, prizpusobeni tahu) zustava ctivy JSON.
 *
 * Format: z JSON zalohy se pole `macros`, `pinned_clips`, `user`, `corrections` a `swipe_log` presunou do pole `sealed`:
 * `{"v":2,"kdf":"pbkdf2-sha256","iter":N,"salt":b64,"iv":b64,"data":b64}`. Klic je AES-256 z hesla (PBKDF2WithHmacSHA256),
 * sifra AES-GCM (overuje i neporusenost). Verze 1 (jen makra a pripnute polozky) jde otevrit dal. Heslo se nikde neuklada; bez nej se sifrovane casti obnovit nedaji.
 * Jen javax.crypto z platformy, zadna zavislost. Cisty Kotlin, takze jde testovat v JVM.
 */
object SealedBackup {
    const val FIELD = "sealed"
    const val ITERATIONS = 200_000
    const val MIN_PASSWORD = 8
    private const val MIN_ITER = 10_000
    private const val MAX_ITER = 2_000_000
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private val AAD = "fazt-backup-sealed-v1".toByteArray(Charsets.UTF_8)
    private val MOVED = listOf("macros", "pinned_clips", "user", "corrections", "swipe_log")
    /** Verze sifrovane casti; starsi aplikace verzi 2 odmitne, misto aby tise zahodila slovnik. */
    private const val VERSION = 2

    /** Je v hodnote nejaka polozka? Slovnik je objekt s vice seznamy, ostatni casti jsou seznamy. */
    private fun hasItems(value: Any?): Boolean = when (value) {
        is JSONArray -> value.length() > 0
        is JSONObject -> value.keys().asSequence().any { hasItems(value.opt(it)) }
        else -> false
    }

    /** Ma zaloha neco, co ma smysl sifrovat? */
    fun hasSealable(json: String): Boolean = try {
        val o = JSONObject(json)
        MOVED.any { hasItems(o.opt(it)) }
    } catch (_: Throwable) {
        false
    }

    /** Obsahuje zaloha sifrovanou cast? */
    fun hasSealed(json: String): Boolean = try {
        JSONObject(json).has(FIELD)
    } catch (_: Throwable) {
        false
    }

    private fun key(password: CharArray, salt: ByteArray, iter: Int): SecretKeySpec {
        val spec = PBEKeySpec(password, salt, iter, 256)
        try {
            return SecretKeySpec(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded, "AES")
        } finally {
            spec.clearPassword()
        }
    }

    /** Zasifruje citlive casti heslem. Vraci novy JSON; vyhazuje vyjimku, kdyz neco selze. */
    fun seal(json: String, password: CharArray, random: SecureRandom = SecureRandom()): String {
        require(password.size >= MIN_PASSWORD) { "heslo je kratke" }
        val o = JSONObject(json)
        val inner = JSONObject()
        for (k in MOVED) {
            o.opt(k)?.let { inner.put(k, it) }
            o.remove(k)
        }
        val salt = ByteArray(SALT_BYTES).also { random.nextBytes(it) }
        val iv = ByteArray(IV_BYTES).also { random.nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key(password, salt, ITERATIONS), GCMParameterSpec(128, iv))
        cipher.updateAAD(AAD)
        val data = cipher.doFinal(inner.toString().toByteArray(Charsets.UTF_8))
        val enc = Base64.getEncoder()
        o.put(
            FIELD,
            JSONObject()
                .put("v", VERSION)
                .put("kdf", "pbkdf2-sha256")
                .put("iter", ITERATIONS)
                .put("salt", enc.encodeToString(salt))
                .put("iv", enc.encodeToString(iv))
                .put("data", enc.encodeToString(data))
        )
        return o.toString()
    }

    /**
     * Rozsifruje a vrati JSON zalohy se zpet vlozenymi citlivymi castmi.
     * Null = spatne heslo, poskozeny nebo nepodporovany soubor.
     */
    fun open(json: String, password: CharArray): String? = try {
        val o = JSONObject(json)
        val s = o.getJSONObject(FIELD)
        val iter = s.getInt("iter")
        if (s.getInt("v") !in 1..VERSION || s.getString("kdf") != "pbkdf2-sha256" || iter !in MIN_ITER..MAX_ITER) {
            null
        } else {
            val dec = Base64.getDecoder()
            val salt = dec.decode(s.getString("salt"))
            val iv = dec.decode(s.getString("iv"))
            if (salt.size < 8 || iv.size != IV_BYTES) {
                null
            } else {
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.DECRYPT_MODE, key(password, salt, iter), GCMParameterSpec(128, iv))
                cipher.updateAAD(AAD)
                val inner = JSONObject(String(cipher.doFinal(dec.decode(s.getString("data"))), Charsets.UTF_8))
                o.remove(FIELD)
                for (k in MOVED) inner.opt(k)?.let { o.put(k, it) }
                o.toString()
            }
        }
    } catch (_: Throwable) {
        null
    }

    /** Odstrani sifrovanou cast bez rozsifrovani (obnova bez maker a pripnutych polozek). Null pri neplatnem JSON. */
    fun strip(json: String): String? = try {
        JSONObject(json).also { it.remove(FIELD) }.toString()
    } catch (_: Throwable) {
        null
    }
}
