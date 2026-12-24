package cz.reallyfast

import org.json.JSONArray
import org.json.JSONObject
import java.math.BigDecimal
import java.nio.ByteBuffer
import java.nio.CharBuffer
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Sifrovani citlivych casti zalohy (slovnik s opravami, zaznam tahu a prizpusobeni, pripnute polozky schranky,
 * hlasove povely, makra). Nastaveni zustava ctivy JSON.
 *
 * Format 3: data zasifruje nahodny klic (AES-256-GCM) a ten je v souboru dvakrat: zamceny klicem z hesla (Argon2id,
 * pocita Rust) a klicem z 12 slov. Ctiva cast souboru je k datum svazana (AAD), takze jeji uprava se pozna.
 * Starsi format 1 a 2 (heslo, PBKDF2) jde dal otevrit. Sifra je javax.crypto z platformy; cisty Kotlin, testovatelne v JVM.
 */
object SealedBackup {
    const val FIELD = "sealed"
    const val VERSION = 3
    const val MEMORY_KIB = 32 * 1024
    const val PASSES = 3

    /** Casti zalohy, ktere si uzivatel vybira, a jejich pole v JSON. */
    val PARTS: Map<String, List<String>> = linkedMapOf(
        "settings" to listOf("settings", "ui_language", "lantern"),
        "dictionary" to listOf("user", "corrections"),
        "swipes" to listOf("swipe_log", "calibration", "tap_calibration"),
        "clips" to listOf("pinned_clips"),
        "voice" to listOf("voice"),
        "macros" to listOf("macros"),
    )
    private val SECRET: List<String> = PARTS.filterKeys { it != "settings" }.values.flatten()

    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val KEY_BYTES = 32
    private const val OLD_MIN_ITER = 10_000
    private const val OLD_MAX_ITER = 2_000_000
    private val OLD_AAD = "fazt-backup-sealed-v1".toByteArray(Charsets.UTF_8)
    private val AAD_PASSWORD = "fazt-key-password-v3".toByteArray(Charsets.UTF_8)
    private val AAD_WORDS = "fazt-key-words-v3".toByteArray(Charsets.UTF_8)

    /** Klic z hesla (Argon2id); v aplikaci ho pocita Rust. */
    fun interface Kdf {
        fun derive(password: ByteArray, salt: ByteArray, memoryKib: Int, passes: Int): ByteArray?
    }

    sealed class Opened {
        class Ok(val json: String) : Opened()
        /** Heslo (slova) nesedi, nebo soubor ten zpusob otevreni nema. */
        object WrongKey : Opened()
        /** Klic sedi, ale soubor byl upraven nebo je poskozeny. */
        object Damaged : Opened()
    }

    /** Ponecha v zaloze jen vybrane casti. */
    fun select(json: String, parts: Set<String>): String {
        val o = JSONObject(json)
        for ((part, keys) in PARTS) if (part !in parts) for (k in keys) o.remove(k)
        return o.toString()
    }

    /** Je v hodnote nejaka polozka? Slovnik je objekt s vice seznamy, ostatni casti jsou seznamy. */
    private fun hasItems(value: Any?): Boolean = when (value) {
        is JSONArray -> value.length() > 0
        is JSONObject -> value.keys().asSequence().any { hasItems(value.opt(it)) }
        else -> false
    }

    /** Ma zaloha neco, co se musi sifrovat? */
    fun hasSealable(json: String): Boolean = try {
        val o = JSONObject(json)
        SECRET.any { hasItems(o.opt(it)) }
    } catch (_: Throwable) {
        false
    }

    /** Obsahuje zaloha sifrovanou cast? */
    fun hasSealed(json: String): Boolean = try {
        JSONObject(json).has(FIELD)
    } catch (_: Throwable) {
        false
    }

    /** Format sifrovane casti (0 = zadna nebo necitelna). */
    fun version(json: String): Int = try {
        JSONObject(json).getJSONObject(FIELD).getInt("v")
    } catch (_: Throwable) {
        0
    }

    private fun b64(bytes: ByteArray): String = Base64.getEncoder().encodeToString(bytes)

    private fun unb64(o: JSONObject, name: String): ByteArray = Base64.getDecoder().decode(o.getString(name))

    private fun random(bytes: Int, random: SecureRandom) = ByteArray(bytes).also { random.nextBytes(it) }

    private fun crypt(mode: Int, key: ByteArray, iv: ByteArray, aad: ByteArray, data: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
        cipher.updateAAD(aad)
        return cipher.doFinal(data)
    }

    /** Jednotny zapis JSON (serazene klice), aby sel spocitat otisk ctive casti. */
    private fun canonical(value: Any?, out: StringBuilder) {
        when (value) {
            is JSONObject -> {
                out.append('{')
                for (k in value.keys().asSequence().sorted()) {
                    out.append(JSONObject.quote(k)).append(':')
                    canonical(value.opt(k), out)
                    out.append(',')
                }
                out.append('}')
            }
            is JSONArray -> {
                out.append('[')
                for (i in 0 until value.length()) {
                    canonical(value.opt(i), out)
                    out.append(',')
                }
                out.append(']')
            }
            is String -> out.append(JSONObject.quote(value))
            is Number -> out.append(BigDecimal(value.toString()).stripTrailingZeros().toPlainString())
            else -> out.append(value.toString())
        }
    }

    private fun dataAad(plain: JSONObject): ByteArray {
        val s = StringBuilder()
        canonical(plain, s)
        return "fazt-data-v3|".toByteArray(Charsets.UTF_8) + MessageDigest.getInstance("SHA-256").digest(s.toString().toByteArray(Charsets.UTF_8))
    }

    private fun passwordKey(password: CharArray, salt: ByteArray, memoryKib: Int, passes: Int, kdf: Kdf): ByteArray? {
        val encoded: ByteBuffer = Charsets.UTF_8.encode(CharBuffer.wrap(password))
        val bytes = ByteArray(encoded.remaining()).also { encoded.get(it) }
        try {
            return kdf.derive(bytes, salt, memoryKib, passes)
        } finally {
            bytes.fill(0)
            if (encoded.hasArray()) encoded.array().fill(0)
        }
    }

    /** 12 slov ma 128 bitu nahody, pomale odvozeni neni potreba. */
    private fun wordsKey(entropy: ByteArray, salt: ByteArray): ByteArray {
        val h = MessageDigest.getInstance("SHA-256")
        h.update(AAD_WORDS)
        h.update(salt)
        return h.digest(entropy)
    }

    /** Zasifruje citlive casti. Vraci novy JSON; vyhazuje vyjimku, kdyz neco selze. */
    fun seal(json: String, password: CharArray, words: ByteArray, kdf: Kdf, random: SecureRandom = SecureRandom()): String {
        require(password.size >= PasswordStrength.MIN_LENGTH) { "heslo je kratke" }
        require(words.size == RecoveryWords.ENTROPY_BYTES) { "chybi slova" }
        val o = JSONObject(json)
        val inner = JSONObject()
        for (k in SECRET) {
            o.opt(k)?.let { inner.put(k, it) }
            o.remove(k)
        }
        val dek = random(KEY_BYTES, random)
        try {
            val iv = random(IV_BYTES, random)
            val data = crypt(Cipher.ENCRYPT_MODE, dek, iv, dataAad(o), inner.toString().toByteArray(Charsets.UTF_8))

            val pwSalt = random(SALT_BYTES, random)
            val pwIv = random(IV_BYTES, random)
            val pwKey = requireNotNull(passwordKey(password, pwSalt, MEMORY_KIB, PASSES, kdf)) { "klic z hesla" }
            val byPassword = JSONObject().put("kdf", "argon2id").put("m", MEMORY_KIB).put("t", PASSES)
                .put("salt", b64(pwSalt)).put("iv", b64(pwIv)).put("key", b64(crypt(Cipher.ENCRYPT_MODE, pwKey, pwIv, AAD_PASSWORD, dek)))
            pwKey.fill(0)

            val wSalt = random(SALT_BYTES, random)
            val wIv = random(IV_BYTES, random)
            val wKey = wordsKey(words, wSalt)
            val byWords = JSONObject().put("salt", b64(wSalt)).put("iv", b64(wIv))
                .put("key", b64(crypt(Cipher.ENCRYPT_MODE, wKey, wIv, AAD_WORDS, dek)))
            wKey.fill(0)

            o.put(FIELD, JSONObject().put("v", VERSION).put("iv", b64(iv)).put("data", b64(data)).put("password", byPassword).put("words", byWords))
            return o.toString()
        } finally {
            dek.fill(0)
        }
    }

    /** Rozbali klic dat a data; `unwrap` vraci klic dat, nebo null, kdyz heslo (slova) nesedi. */
    private fun openV3(json: String, unwrap: (JSONObject) -> ByteArray?): Opened = try {
        val o = JSONObject(json)
        val s = o.getJSONObject(FIELD)
        o.remove(FIELD)
        val dek = try {
            unwrap(s)
        } catch (_: Throwable) {
            null
        }
        if (s.getInt("v") != VERSION || dek == null) {
            Opened.WrongKey
        } else {
            val plain = crypt(Cipher.DECRYPT_MODE, dek, unb64(s, "iv"), dataAad(o), unb64(s, "data"))
            dek.fill(0)
            val inner = JSONObject(String(plain, Charsets.UTF_8))
            for (k in SECRET) inner.opt(k)?.let { o.put(k, it) }
            Opened.Ok(o.toString())
        }
    } catch (_: Throwable) {
        Opened.Damaged
    }

    fun openWithPassword(json: String, password: CharArray, kdf: Kdf): Opened {
        if (version(json) < VERSION) return openOld(json, password)
        return openV3(json) { s ->
            val p = s.getJSONObject("password")
            // Meze parametru hlida i Rust (soubor je cizi vstup).
            val key = if (p.getString("kdf") != "argon2id") null else passwordKey(password, unb64(p, "salt"), p.getInt("m"), p.getInt("t"), kdf)
            key?.let { crypt(Cipher.DECRYPT_MODE, it, unb64(p, "iv"), AAD_PASSWORD, unb64(p, "key")) }
        }
    }

    fun openWithWords(json: String, entropy: ByteArray): Opened = openV3(json) { s ->
        val w = s.getJSONObject("words")
        crypt(Cipher.DECRYPT_MODE, wordsKey(entropy, unb64(w, "salt")), unb64(w, "iv"), AAD_WORDS, unb64(w, "key"))
    }

    /** Zalohy starsich verzi aplikace: jen heslo, PBKDF2-SHA256. */
    private fun openOld(json: String, password: CharArray): Opened = try {
        val o = JSONObject(json)
        val s = o.getJSONObject(FIELD)
        val iter = s.getInt("iter")
        if (s.getInt("v") !in 1..2 || s.getString("kdf") != "pbkdf2-sha256" || iter !in OLD_MIN_ITER..OLD_MAX_ITER) {
            Opened.Damaged
        } else {
            val spec = PBEKeySpec(password, unb64(s, "salt"), iter, 256)
            val key = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
            spec.clearPassword()
            val plain = try {
                crypt(Cipher.DECRYPT_MODE, key, unb64(s, "iv"), OLD_AAD, unb64(s, "data"))
            } catch (_: Throwable) {
                null
            }
            if (plain == null) {
                Opened.WrongKey
            } else {
                val inner = JSONObject(String(plain, Charsets.UTF_8))
                o.remove(FIELD)
                for (k in SECRET) inner.opt(k)?.let { o.put(k, it) }
                Opened.Ok(o.toString())
            }
        }
    } catch (_: Throwable) {
        Opened.Damaged
    }

    /** Odstrani sifrovanou cast bez rozsifrovani (obnova jen ctive casti). Null pri neplatnem JSON. */
    fun strip(json: String): String? = try {
        JSONObject(json).also { it.remove(FIELD) }.toString()
    } catch (_: Throwable) {
        null
    }
}
