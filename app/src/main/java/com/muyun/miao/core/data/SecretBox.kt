package com.muyun.miao.core.data

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * 敏感字段本地加密（v0.1.60，依据 2026-12-19 安全审计问题 4）：
 * - 使用 Android Keystore 中的 AES-256-GCM 密钥加密 API Key / 备用 Key / 自定义请求头；
 * - 密文带 `MIAOENC1:` 前缀，旧明文数据读取时原样兼容，下次保存自动迁移为密文；
 * - 解密失败（如密钥丢失/换机）返回空串，相当于要求用户重新填写 Key，不崩溃。
 */
object SecretBox {
    private const val ALIAS = "miao_secret_v1"
    private const val PREFIX = "MIAOENC1:"

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return gen.generateKey()
    }

    fun encrypt(plain: String): String {
        if (plain.isEmpty() || plain.startsWith(PREFIX)) return plain
        return runCatching {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, key())
            val iv = Base64.encodeToString(cipher.iv, Base64.NO_WRAP)
            val data = Base64.encodeToString(cipher.doFinal(plain.toByteArray(Charsets.UTF_8)), Base64.NO_WRAP)
            PREFIX + iv + ":" + data
        }.getOrDefault(plain)
    }

    /** 旧明文原样返回；密文解密失败返回空串（如同需要重新填写）。 */
    fun decrypt(stored: String): String {
        if (!stored.startsWith(PREFIX)) return stored
        return runCatching {
            val body = stored.removePrefix(PREFIX)
            val idx = body.indexOf(':')
            if (idx <= 0) return@runCatching ""
            val iv = Base64.decode(body.substring(0, idx), Base64.NO_WRAP)
            val data = Base64.decode(body.substring(idx + 1), Base64.NO_WRAP)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(data), Charsets.UTF_8)
        }.getOrDefault("")
    }
}
