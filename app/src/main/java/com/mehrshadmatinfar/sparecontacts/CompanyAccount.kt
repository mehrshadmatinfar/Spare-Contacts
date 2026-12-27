package com.mehrshadmatinfar.sparecontacts

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.compose.runtime.*
import java.security.KeyStore
import java.util.Base64
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.*
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.json.JSONObject

// Never put the secret in a saved instance state, a contact export or a generated toString.
internal class CompanyAccount(
    val endpoint: String,
    val email: String,
    val login: String,
    val password: String,
    val protocol: String,
    val method: Method = Method.Active,
    val id: String = UUID.randomUUID().toString(),
    val name: String = "",
    val icon: Int = 0,
    val photo: String? = null,
    val mode: Int = 0,
) {
    val title
        get() = name.ifBlank { email.ifBlank { login.ifBlank { method.title } } }

    val identity
        get() =
            listOf(
                method.name,
                if (method == Method.Device) "" else endpoint,
                email.lowercase(),
                login.lowercase(),
                if (method == Method.Graph) name.lowercase() else "",
            )

    fun customize(label: String, symbol: Int, image: String?) =
        CompanyAccount(
            endpoint,
            email,
            login,
            password,
            protocol,
            method,
            id,
            label.trim(),
            symbol,
            image,
            mode,
        )

    fun json(secrets: Boolean): JSONObject =
        JSONObject()
            .put("endpoint", endpoint)
            .put("email", email)
            .put("login", login)
            .put("protocol", protocol)
            .put("method", method.name)
            .put("name", name)
            .put("icon", icon)
            .put("photo", photo)
            .put("mode", mode)
            .apply {
                if (secrets && method != Method.Graph && method != Method.Device)
                    put("password", password)
            }

    fun seal(key: SecretKey): String {
        val payload = json(true).toString().toByteArray()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        require(cipher.iv.size == 12)
        return Base64.getEncoder().encodeToString(cipher.iv + cipher.doFinal(payload))
    }

    companion object {
        fun open(
            key: SecretKey,
            encoded: String,
            id: String = UUID.randomUUID().toString(),
        ): CompanyAccount {
            val payload = Base64.getDecoder().decode(encoded)
            require(payload.size >= 28)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, payload, 0, 12))
            val obj = JSONObject(cipher.doFinal(payload, 12, payload.size - 12).decodeToString())
            return parse(obj, id)
        }

        fun parse(
            obj: JSONObject,
            id: String = UUID.randomUUID().toString(),
            restoring: Boolean = false,
        ): CompanyAccount {
            val method = Method.valueOf(obj.optString("method", id))
            val endpoint = obj.getString("endpoint")
            val mode = obj.optInt("mode", if (method == Method.Dav) 1 else 0)
            require(mode in 0..2)
            when (method) {
                Method.Active -> {
                    require(activeEndpoint(endpoint).toString() == endpoint)
                    require(obj.getString("protocol") in listOf("12.1", "14.1", "16.1"))
                }
                Method.Ews -> require(exchangeEndpoint(endpoint).toString() == endpoint)
                Method.Dav ->
                    require(
                        endpoint.toHttpUrl().let {
                            it.isHttps &&
                                it.username.isEmpty() &&
                                it.password.isEmpty() &&
                                it.query == null &&
                                it.fragment == null
                        }
                    )
                Method.Graph -> require(endpoint.isNotBlank() && endpoint.length <= 256)
                Method.Device -> require(endpoint.isEmpty() || endpoint.toLongOrNull() != null)
            }
            val photo = obj.optString("photo").takeIf { it.isNotEmpty() }
            if (photo != null)
                require(photo.length <= 256000 && Base64.getDecoder().decode(photo).size <= 192000)
            val name = obj.optString("name")
            require(
                name.length <= 100 &&
                    obj.getString("email").length <= 512 &&
                    obj.getString("login").length <= 512
            )
            return CompanyAccount(
                if (restoring && method == Method.Device) "" else endpoint,
                obj.getString("email"),
                obj.getString("login"),
                if (method == Method.Device || method == Method.Graph) ""
                else obj.optString("password"),
                obj.getString("protocol"),
                method,
                id,
                name,
                obj.optInt("icon").coerceIn(0, 5),
                photo,
                mode,
            )
        }
    }
}

internal class CompanyVault(context: Context, private val method: String) {
    private val alias = "directory.v1.$method"
    private val prefs =
        context.applicationContext.getSharedPreferences("directory_secrets", Context.MODE_PRIVATE)

    private fun store() = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    fun load(): CompanyAccount? {
        val encrypted = prefs.getString(alias, null) ?: return null
        return CompanyAccount.open(store().getKey(alias, null) as SecretKey, encrypted, method)
    }

    fun save(account: CompanyAccount) {
        // Enforce the same limits on write and on the next application start.
        CompanyAccount.parse(account.json(true), method)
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

// The original Active, Ews and Dav aliases remain valid. New profiles have distinct UUIDs.
internal class AccountBook(private val context: Context) {
    var items by mutableStateOf<List<CompanyAccount>>(emptyList())
        private set

    var loading by mutableStateOf(true)
        private set

    var unreadable by mutableStateOf(emptyList<String>())
        private set

    val sessions = mutableStateMapOf<String, String>()
    private val rejected = mutableStateMapOf<String, Boolean>()

    fun requireSignIn(id: String) {
        sessions.remove(id)
        rejected[id] = true
    }

    fun connected(a: CompanyAccount) =
        rejected[a.id] != true &&
            when (a.method) {
                Method.Graph -> sessions.containsKey(a.id)
                Method.Device -> a.endpoint.isNotEmpty()
                else -> a.password.isNotEmpty()
            }

    suspend fun load() {
        val failed = mutableListOf<String>()
        items =
            withContext(Dispatchers.IO) {
                context
                    .getSharedPreferences("directory_secrets", Context.MODE_PRIVATE)
                    .all
                    .keys
                    .filter { it.startsWith("directory.v1.") }
                    .mapNotNull { key ->
                        val id = key.removePrefix("directory.v1.")
                        runCatching { CompanyVault(context, id).load() }
                            .onFailure { failed.add(id) }
                            .getOrNull()
                    }
                    .sortedBy { it.title.lowercase() }
            }
        unreadable = failed
        loading = false
    }

    suspend fun save(a: CompanyAccount, token: String? = null, signedIn: Boolean = false) {
        check(!loading)
        check(items.none { it.id != a.id && it.identity == a.identity })
        withContext(NonCancellable) {
            withContext(Dispatchers.IO) { CompanyVault(context, a.id).save(a) }
            items = (items.filterNot { it.id == a.id } + a).sortedBy { it.title.lowercase() }
            if (signedIn) rejected.remove(a.id)
            if (token != null) sessions[a.id] = token
        }
    }

    suspend fun remove(id: String) {
        withContext(NonCancellable) {
            withContext(Dispatchers.IO) { CompanyVault(context, id).forget() }
            items = items.filterNot { it.id == id }
            unreadable = unreadable - id
            sessions.remove(id)
            rejected.remove(id)
        }
    }

    suspend fun restore(records: List<CompanyAccount>): Int {
        var added = 0
        for (a in records) {
            if (items.any { it.identity == a.identity }) continue
            save(a)
            added++
        }
        return added
    }
}
