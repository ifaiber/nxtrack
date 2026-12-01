package com.saldoclaro.app.assistant

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import java.io.File
import java.io.FileNotFoundException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

internal fun parseAssistantKey(input: String, service: AssistantService): String? {
    val key = input.trim()
    val valid = when (service) {
        AssistantService.GEMINI -> key.isNotEmpty() && key.all { it in '!'..'~' }
        AssistantService.GROQ -> key.length in 12..200 && key.all {
            it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' || it == '-' || it == '_'
        }
    }
    return key.takeIf { valid }
}

internal class AssistantCredentials(context: Context, service: AssistantService) {
    private val path = File(context.noBackupFilesDir, "${service.storageId}-key.enc")
    private val file = AtomicFile(path)
    private val alias = "saldo_claro_assistant_${service.storageId}"
    private val transformation = "AES/GCM/NoPadding"

    fun configured() = path.exists()

    @Synchronized
    fun read(): String? {
        val encrypted = try { file.readFully() } catch (_: FileNotFoundException) { return null }
        check(encrypted.size > 28)
        val key = store().getKey(alias, null) as? SecretKey ?: error("Encryption key unavailable")
        val cipher = Cipher.getInstance(transformation)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, encrypted, 0, 12))
        return cipher.doFinal(encrypted, 12, encrypted.size - 12).toString(Charsets.UTF_8)
    }

    @Synchronized
    fun save(value: String) {
        val cipher = Cipher.getInstance(transformation)
        val key = store().getKey(alias, null) as? SecretKey ?: generateKey()
        cipher.init(Cipher.ENCRYPT_MODE, key)
        check(cipher.iv.size == 12)
        val payload = cipher.iv + cipher.doFinal(value.toByteArray(Charsets.UTF_8))
        val output = file.startWrite()
        try {
            output.write(payload)
            file.finishWrite(output)
        } catch (exception: Exception) {
            file.failWrite(output)
            throw exception
        }
    }

    @Synchronized
    fun clear() {
        file.delete()
        store().deleteEntry(alias)
    }

    private fun store() = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    private fun generateKey(): SecretKey =
        KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setKeySize(256).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
        }.generateKey()
}
