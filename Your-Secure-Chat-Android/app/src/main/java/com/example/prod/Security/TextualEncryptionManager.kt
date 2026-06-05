package com.example.prod.security

import android.util.Base64
import android.util.Log
import java.nio.charset.Charset
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.SecretKeySpec

object TextualEncryptionManager {

    private const val TAG = "🔐TextualEncryption"
    private const val ALGORITHM = "AES"

    // --- Derive a fixed-length AES key from a string ---
    private fun generateKey(key: String): SecretKey {
        Log.d(TAG, "🔑 Generating key from: \"$key\"")
        val digest = MessageDigest.getInstance("SHA-256")
        val bytes = key.toByteArray(Charset.forName("UTF-8"))
        val hash = digest.digest(bytes)
        val shortKey = hash.copyOf(16) // AES-128
        Log.d(TAG, "🔑 Derived key (hex): ${shortKey.joinToString("") { "%02x".format(it) }}")
        return SecretKeySpec(shortKey, ALGORITHM)
    }

    // --- Encrypt text with a key ---
    fun encrypt(text: String, key: String): String {
        return try {
            Log.d(TAG, "🔒 Encrypting: \"$text\" with key=\"$key\"")
            val secretKey = generateKey(key)
            val cipher = Cipher.getInstance("AES/ECB/PKCS5Padding")
            cipher.init(Cipher.ENCRYPT_MODE, secretKey)
            val encryptedBytes = cipher.doFinal(text.toByteArray(Charset.forName("UTF-8")))
            val encryptedBase64 = Base64.encodeToString(encryptedBytes, Base64.NO_WRAP)
            Log.d(TAG, "✅ Encrypted (Base64): $encryptedBase64")
            encryptedBase64
        } catch (e: Exception) {
            Log.e(TAG, "❌ Encryption failed: ${e.message}", e)
            text // fallback: return original plain text if encryption fails
        }
    }

    // --- Decrypt text with a key ---
    fun decrypt(encryptedText: String, key: String): String {
        return try {
            Log.d(TAG, "🔓 Decrypting: \"$encryptedText\" with key=\"$key\"")
            val secretKey = generateKey(key)
            val cipher = Cipher.getInstance("AES/ECB/PKCS5Padding")
            cipher.init(Cipher.DECRYPT_MODE, secretKey)
            val decodedBytes = Base64.decode(encryptedText, Base64.NO_WRAP)
            val decryptedBytes = cipher.doFinal(decodedBytes)
            val decryptedText = String(decryptedBytes, Charset.forName("UTF-8"))
            Log.d(TAG, "✅ Decrypted: \"$decryptedText\"")
            decryptedText
        } catch (e: Exception) {
            Log.e(TAG, "❌ Decryption failed: ${e.message}", e)
            "decryption failed" // fallback text
        }
    }
}
