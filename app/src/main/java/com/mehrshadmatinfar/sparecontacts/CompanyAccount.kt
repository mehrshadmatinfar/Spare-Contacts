package com.mehrshadmatinfar.sparecontacts

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import org.json.JSONObject

// Never put the secret in a saved instance state, a contact export or a generated toString.
internal class CompanyAccount(
    val endpoint: String,
    val email: String,
    val login: String,
    val password: String,
    val protocol: String,
) {
    fun seal(key: SecretKey): String {
        val payload =
            JSONObject()
                .put("endpoint", endpoint)
                .put("email", email)
                .put("login", login)
                .put("password", password)
                .put("protocol", protocol)
                .toString()
                .toByteArray()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        require(cipher.iv.size == 12)
        return Base64.getEncoder().encodeToString(cipher.iv + cipher.doFinal(payload))
    }

    companion object {
        fun open(key: SecretKey, encoded: String): CompanyAccount {
            val payload = Base64.getDecoder().decode(encoded)
            require(payload.size >= 28)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, payload, 0, 12))
            val obj = JSONObject(cipher.doFinal(payload, 12, payload.size - 12).decodeToString())
            return CompanyAccount(
                obj.getString("endpoint"),
                obj.getString("email"),
                obj.getString("login"),
                obj.getString("password"),
                obj.getString("protocol"),
            )
        }
    }
}

internal class CompanyVault(context: Context, method: String) {
    private val alias = "directory.v1.$method"
    private val prefs =
        context.applicationContext.getSharedPreferences("directory_secrets", Context.MODE_PRIVATE)

    private fun store() = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    fun load(): CompanyAccount? {
        val encrypted = prefs.getString(alias, null) ?: return null
        return CompanyAccount.open(store().getKey(alias, null) as SecretKey, encrypted)
    }

    fun save(account: CompanyAccount) {
        val key =
            store().getKey(alias, null) as? SecretKey
                ?: KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
                    .run {
                        init(
                            KeyGenParameterSpec.Builder(
                                    alias,
                                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                                )
                                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                                .setKeySize(256)
                                .build()
                        )
                        generateKey()
                    }
        check(prefs.edit().putString(alias, account.seal(key)).commit())
    }

    fun forget() {
        val removed = prefs.edit().remove(alias).commit()
        store().deleteEntry(alias)
        check(removed)
    }
}
