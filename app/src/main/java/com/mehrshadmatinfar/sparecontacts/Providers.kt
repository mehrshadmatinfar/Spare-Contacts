package com.mehrshadmatinfar.sparecontacts

import android.content.Context
import android.util.Xml
import com.mehrshadmatinfar.sparecontacts.data.SpareContact
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException
import kotlinx.coroutines.*
import okhttp3.*
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser

class ProviderFailure(val reason: String) : Exception()

data class DeviceCode(val code: String, val url: String)

fun Context.record(provider: String, message: String) {
    val log = settings.getString("log", "").orEmpty()
    val entry =
        "v${BuildConfig.VERSION_NAME} · ${Instant.now().truncatedTo(ChronoUnit.SECONDS)} · $provider · $message"
    settings
        .edit()
        .putString("log", (entry + "\n" + log).lines().take(30).joinToString("\n"))
        .apply()
}

fun diagnostic(e: Exception) =
    when (e) {
        is ProviderFailure -> e.reason
        is SSLException -> "TLS error. Check the server certificate and device clock."
        is UnknownHostException -> "Host not found. Check the address and internet connection."
        is SocketTimeoutException -> "Request timed out. Try again on a stable network."
        is java.io.IOException -> "Could not connect. Check your connection or server."
        is SecurityException -> "Permission denied. Review the app permissions."
        is IllegalArgumentException -> "Invalid address, invalid data or response above 16 MiB."
        else -> "Unexpected response. Check the provider and address book format."
    }

internal class ContactResponse(val status: Int, val mime: String?, val bytes: ByteArray)

object Providers {
    private val client =
        OkHttpClient.Builder()
            .retryOnConnectionFailure(false)
            .followRedirects(false)
            .followSslRedirects(false)
            .callTimeout(40, TimeUnit.SECONDS)
            .build()
    private const val AUTH = "https://login.microsoftonline.com/common/oauth2/v2.0/"

    internal fun request(req: Request, poll: Boolean = false): String =
        response(req, poll).bytes.decodeToString()

    internal fun response(req: Request, poll: Boolean = false): ContactResponse {
        client.newCall(req).execute().use { response ->
            if (response.isSuccessful || (poll && response.code == 400))
                return ContactResponse(
                    response.code,
                    response.header("Content-Type")?.substringBefore(';')?.trim()?.lowercase(),
                    requireNotNull(response.body).byteStream().limited(),
                )
            if (response.code == 401) {
                val offered =
                    response
                        .headers("WWW-Authenticate")
                        .flatMap { it.split(",") }
                        .map { it.trim().substringBefore(" ").lowercase() }
                        .filter { it in setOf("ntlm", "negotiate", "basic", "bearer", "digest") }
                        .distinct()
                val detail = if (offered.isEmpty()) "unspecified" else offered.joinToString(", ")
                val hint =
                    if (offered.isNotEmpty() && "basic" !in offered)
                        "Check the required sign-in method with IT."
                    else "Check username and access policy before retrying."
                throw ProviderFailure("HTTP 401. Authentication advertised: $detail. $hint")
            }
            val advice =
                when (response.code) {
                    400 -> "Check the client ID, requested permissions or server URL."
                    449 -> "Device provisioning required. Use your approved company app."
                    403 -> "Access denied. Check your organization’s policy."
                    404,
                    405 -> "Check the service address with your provider."
                    429 -> "Too many requests. Retry later."
                    in 300..399 -> "Redirect blocked. Use the final HTTPS URL."
                    else -> "Check that this server supports the selected service."
                }
            throw ProviderFailure("HTTP ${response.code}. $advice")
        }
    }

    fun cardDav(url: String, username: String, password: String): List<SpareContact> {
        val collection = url.trim().toHttpUrl()
        require(
            collection.isHttps && collection.username.isEmpty() && collection.password.isEmpty()
        )
        val xml =
            """<c:addressbook-query xmlns:d="DAV:" xmlns:c="urn:ietf:params:xml:ns:carddav">
            <d:prop><c:address-data/></d:prop><c:filter/></c:addressbook-query>"""
        val result =
            request(
                Request.Builder()
                    .url(collection)
                    .header("Authorization", Credentials.basic(username, password, Charsets.UTF_8))
                    .header("Depth", "1")
                    .method(
                        "REPORT",
                        xml.toRequestBody("application/xml; charset=utf-8".toMediaType()),
                    )
                    .build()
            )
        require(!result.contains("<!DOCTYPE", true))
        val parser = Xml.newPullParser()
        parser.setInput(result.reader())
        val records = mutableListOf<SpareContact>()
        while (parser.next() != XmlPullParser.END_DOCUMENT) {
            if (parser.eventType == XmlPullParser.START_TAG && parser.name == "address-data")
                records += Transfer.parseCards(parser.nextText())
            require(records.size <= 10000)
        }
        return records
    }

    private fun auth(endpoint: String, form: FormBody): JSONObject {
        val json =
            JSONObject(request(Request.Builder().url(AUTH + endpoint).post(form).build(), true))
        if (
            json.has("error") &&
                json.optString("error") !in listOf("authorization_pending", "slow_down")
        ) {
            val detail =
                when (json.optString("error")) {
                    "expired_token" -> "Sign-in expired. Start again."
                    "authorization_declined",
                    "access_denied" -> "Permission denied. Check account policy."
                    "invalid_client",
                    "unauthorized_client" -> "Check the public client registration."
                    else -> "Check the client ID and enable public client flows."
                }
            throw ProviderFailure("OAuth error. $detail")
        }
        return json
    }

    suspend fun microsoft(id: String, show: suspend (DeviceCode?) -> Unit): List<SpareContact> =
        graph(token(id, "Contacts.Read", show))

    internal suspend fun token(
        id: String,
        permission: String,
        show: suspend (DeviceCode?) -> Unit,
    ): String {
        val device =
            auth(
                "devicecode",
                FormBody.Builder()
                    .add("client_id", id)
                    .add("scope", "https://graph.microsoft.com/$permission")
                    .build(),
            )
        val url = device.getString("verification_uri").toHttpUrl()
        require(
            url.isHttps &&
                url.host in
                    setOf(
                        "microsoft.com",
                        "www.microsoft.com",
                        "login.microsoftonline.com",
                        "aka.ms",
                    )
        )
        show(DeviceCode(device.getString("user_code"), url.toString()))
        var interval = device.optLong("interval", 5).coerceAtLeast(5)
        val until = System.currentTimeMillis() + device.getLong("expires_in") * 1000
        while (System.currentTimeMillis() < until) {
            delay(interval * 1000)
            val token =
                auth(
                    "token",
                    FormBody.Builder()
                        .add("client_id", id)
                        .add("grant_type", "urn:ietf:params:oauth:grant-type:device_code")
                        .add("device_code", device.getString("device_code"))
                        .build(),
                )
            if (token.has("access_token")) {
                show(null)
                return token.getString("access_token")
            }
            if (token.optString("error") == "slow_down") interval += 5
        }
        throw ProviderFailure("Sign-in expired. Try again.")
    }

    internal suspend fun graph(
        token: String,
        directory: Boolean = false,
        search: String = "",
    ): List<SpareContact> {
        val contacts = mutableListOf<SpareContact>()
        var url =
            if (directory) {
                val endpoint =
                    "https://graph.microsoft.com/v1.0/users"
                        .toHttpUrl()
                        .newBuilder()
                        .addQueryParameter("\$select", "id,displayName,mail,userPrincipalName")
                        .addQueryParameter("\$top", "100")
                if (search.isNotBlank()) {
                    val safe = search.trim().replace("'", "''")
                    endpoint.addQueryParameter(
                        "\$filter",
                        "startswith(displayName,'$safe') or startswith(mail,'$safe')",
                    )
                }
                endpoint.build().toString()
            } else
                "https://graph.microsoft.com/v1.0/me/contacts?\$top=100&\$select=displayName,mobilePhone,businessPhones,homePhones,emailAddresses,birthday,jobTitle,nickName"
        var pages = 0
        while (url.isNotBlank()) {
            currentCoroutineContext().ensureActive()
            val endpoint = url.toHttpUrl()
            require(
                endpoint.isHttps &&
                    endpoint.host == "graph.microsoft.com" &&
                    endpoint.port == 443 &&
                    ++pages <= 100
            )
            val page =
                JSONObject(
                    request(
                        Request.Builder()
                            .url(endpoint)
                            .header("Authorization", "Bearer $token")
                            .build()
                    )
                )
            val array = page.getJSONArray("value")
            for (i in 0 until array.length()) {
                val o = array.getJSONObject(i)
                val phones = mutableListOf<String>()
                if (!o.isNull("mobilePhone")) phones += o.getString("mobilePhone")
                for (key in listOf("businessPhones", "homePhones")) {
                    val group = o.optJSONArray(key) ?: continue
                    for (k in 0 until group.length()) phones += group.getString(k)
                }
                val email =
                    if (directory) {
                        listOf("mail", "userPrincipalName")
                            .firstNotNullOfOrNull { key -> o.optString(key).takeIf { '@' in it } }
                            .orEmpty()
                    } else
                        o.optJSONArray("emailAddresses")
                            ?.optJSONObject(0)
                            ?.optString("address")
                            .orEmpty()
                val name = if (o.isNull("displayName")) "" else o.getString("displayName")
                val title = name.ifBlank { phones.firstOrNull() ?: email }
                if (title.isNotBlank())
                    contacts +=
                        SpareContact(
                                name = title,
                                nickname =
                                    if (o.isNull("nickName")) "" else o.getString("nickName"),
                                job = if (o.isNull("jobTitle")) "" else o.getString("jobTitle"),
                                phone = phones.distinct().joinToString("\n"),
                                email = email,
                            )
                            .withBirthday(parseBirth(o.optString("birthday")))
                            .clean()
            }
            if (directory && search.isNotBlank()) break
            url = if (page.isNull("@odata.nextLink")) "" else page.getString("@odata.nextLink")
        }
        return contacts
    }
}
