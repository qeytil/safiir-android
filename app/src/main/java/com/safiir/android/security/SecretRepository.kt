package com.safiir.android.security

import android.content.Context
import java.io.File

class SecretRepository(context: Context) {

    private val dir = File(context.filesDir, "secrets").apply { if (!exists()) mkdirs() }
    private val crypto = SecretCrypto()
    private val available: Boolean by lazy { crypto.isAvailable() }

    fun isAvailable(): Boolean = available

    @Synchronized
    fun save(keyId: String, plaintext: String): Boolean {
        return try {
            File(dir, keyId + ".bin").writeText(crypto.encrypt(plaintext))
            true
        } catch (t: Throwable) {
            false
        }
    }

    @Synchronized
    fun load(keyId: String): String? {
        val file = File(dir, keyId + ".bin")
        if (!file.exists()) return null
        return try {
            crypto.decrypt(file.readText())
        } catch (t: Throwable) {
            null
        }
    }

    @Synchronized
    fun delete(keyId: String) {
        File(dir, keyId + ".bin").delete()
    }

    fun has(keyId: String): Boolean = File(dir, keyId + ".bin").exists()
}
