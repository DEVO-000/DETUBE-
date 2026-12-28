package com.nothingtube.app.data

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

object SecureStorage {
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val KEY_ALIAS = "nothingtube_master_aes_v1"
    private const val ENC_PREFIX = "enc_v1:"
    private const val GCM_TAG_BITS = 128
    const val DEFAULT_E2EE_ITERATIONS = 310_000
    private val secureRandom = SecureRandom()

    private val botTokenRegex = Regex("bot\\d{6,}:[A-Za-z0-9_-]{20,}")
    private val authHeaderRegex = Regex("(?i)(SAPISIDHASH|SAPISID1PHASH|SAPISID3PHASH|Bearer)\\s+[A-Za-z0-9_\\-.:/+=]+")
    private val proxyAuthHeaderRegex = Regex("(?i)Proxy-Authorization:\\s*[^\\r\\n]+")
    private val vpnUriRegex = Regex("(?i)(?:vless|vmess|hy2|hysteria2|trojan|ss|socks5?)://[^\\s]+")
    private val httpCredsUriRegex = Regex("(?i)https?://[^/\\s:@]+:[^/\\s@]+@[^\\s]+")
    private val subUrlRegex = Regex("(?i)https?://[^\\s]+(?:/sub/|/subscribe|/subscription|[?&](?:sub|token)=)[^\\s]*")
    private val cookiePairRegex = Regex("(?i)(SAPISID|__Secure-3PAPISID|__Secure-1PAPISID|__Secure-1PSID|__Secure-3PSID|__Secure-1PSIDTS|__Secure-3PSIDTS|__Secure-1PSIDCC|__Secure-3PSIDCC|SIDCC|PSID|LSID|SID|HSID|SSID|APISID|LOGIN_INFO)=[^;\\s]+")
    private val querySecretRegex = Regex("([?&](?:sig|s|n|key|token|ip|cver|auth|cookie|TL|rapt|dsh|code|pbk|sid|obfs-password|password)=)[^&\\s]+", RegexOption.IGNORE_CASE)

    private fun getOrCreateKey(): SecretKey? {
        return synchronized(this) {
            try {
                val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
                val existing = ks.getKey(KEY_ALIAS, null) as? SecretKey
                if (existing != null) return@synchronized existing
                val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
                val spec = KeyGenParameterSpec.Builder(
                    KEY_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build()
                keyGen.init(spec)
                keyGen.generateKey()
            } catch (_: Throwable) {
                null
            }
        }
    }

    fun isEncrypted(value: String?): Boolean = value?.startsWith(ENC_PREFIX) == true

    fun encryptStrict(plain: String): Result<String> {
        if (plain.isEmpty()) return Result.success("")
        val enc = encryptOrNull(plain)
        return if (!enc.isNullOrBlank()) {
            Result.success(enc)
        } else {
            Result.failure(IllegalStateException("Android KeyStore недоступен — секрет не сохранён в открытом виде"))
        }
    }

    fun encryptOrNull(plain: String): String? {
        if (plain.isEmpty()) return ""
        val key = getOrCreateKey() ?: return null
        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val iv = cipher.iv
            val ct = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
            val packed = ByteArray(1 + iv.size + ct.size)
            packed[0] = iv.size.toByte()
            System.arraycopy(iv, 0, packed, 1, iv.size)
            System.arraycopy(ct, 0, packed, 1 + iv.size, ct.size)
            ENC_PREFIX + Base64.encodeToString(packed, Base64.NO_WRAP)
        } catch (_: Throwable) {
            null
        }
    }

    fun encrypt(plain: String): String {
        if (plain.isEmpty()) return ""
        return encryptOrNull(plain) ?: ""
    }

    fun decrypt(stored: String?): String {
        if (stored.isNullOrEmpty()) return ""
        if (!stored.startsWith(ENC_PREFIX)) return stored
        val key = getOrCreateKey() ?: return ""
        return try {
            val packed = Base64.decode(stored.removePrefix(ENC_PREFIX), Base64.DEFAULT)
            if (packed.size < 20) return ""
            val ivLen = packed[0].toInt() and 0xFF
            if (ivLen !in 8..32 || packed.size <= 1 + ivLen + 16) return ""
            val iv = packed.copyOfRange(1, 1 + ivLen)
            val ct = packed.copyOfRange(1 + ivLen, packed.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(ct), Charsets.UTF_8)
        } catch (_: Throwable) {
            ""
        }
    }

    fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun deriveAesKey(passphrase: String, salt: ByteArray, iterations: Int): SecretKeySpec {
        val safeIters = iterations.coerceIn(12_000, 600_000)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, safeIters, 256)
        val encoded = factory.generateSecret(spec).encoded
        return SecretKeySpec(encoded, "AES")
    }

    fun aesGcmEncryptWithPassphrase(
        plain: String,
        passphrase: String,
        iterations: Int = DEFAULT_E2EE_ITERATIONS
    ): Pair<String, String> {
        val salt = ByteArray(16).also { secureRandom.nextBytes(it) }
        val iv = ByteArray(12).also { secureRandom.nextBytes(it) }
        val key = deriveAesKey(passphrase, salt, iterations)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val ct = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        val packed = ByteArray(iv.size + ct.size)
        System.arraycopy(iv, 0, packed, 0, iv.size)
        System.arraycopy(ct, 0, packed, iv.size, ct.size)
        return Base64.encodeToString(salt, Base64.NO_WRAP) to Base64.encodeToString(packed, Base64.NO_WRAP)
    }

    fun aesGcmDecryptWithPassphrase(
        payloadB64: String,
        saltB64: String,
        passphrase: String,
        iterations: Int = DEFAULT_E2EE_ITERATIONS
    ): String? {
        return try {
            val salt = Base64.decode(saltB64, Base64.DEFAULT)
            val packed = Base64.decode(payloadB64, Base64.DEFAULT)
            if (salt.size < 8 || packed.size <= 28) return null
            val iv = packed.copyOfRange(0, 12)
            val ct = packed.copyOfRange(12, packed.size)
            val key = deriveAesKey(passphrase, salt, iterations)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(ct), Charsets.UTF_8)
        } catch (_: Throwable) {
            null
        }
    }

    fun redactSensitive(raw: String): String {
        if (raw.isBlank()) return raw
        var s = vpnUriRegex.replace(raw, "[VPN_KEY_REDACTED]")
        s = subUrlRegex.replace(s, "[SUB_URL_REDACTED]")
        s = httpCredsUriRegex.replace(s, "[PROXY_URI_REDACTED]")
        s = proxyAuthHeaderRegex.replace(s, "Proxy-Authorization: [REDACTED]")
        s = botTokenRegex.replace(s, "bot[REDACTED]")
        s = authHeaderRegex.replace(s, "$1 [REDACTED]")
        s = cookiePairRegex.replace(s, "$1=[REDACTED]")
        s = querySecretRegex.replace(s, "$1[REDACTED]")
        return s
    }
}
