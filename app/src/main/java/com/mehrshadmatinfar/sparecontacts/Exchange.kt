package com.mehrshadmatinfar.sparecontacts

import com.mehrshadmatinfar.sparecontacts.data.SpareContact
import javax.xml.parsers.DocumentBuilderFactory
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import okhttp3.Credentials
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.w3c.dom.Element
import org.xml.sax.InputSource

/** OWA is a web UI. Only use its HTTPS origin to suggest the Exchange Web Services address. */
fun exchangeEndpoint(input: String): HttpUrl {
    val raw = input.trim()
    require(
        raw.isNotBlank() && '\\' !in raw && '@' !in raw.substringBefore('?').substringBefore('#')
    )
    val url = (if ("://" in raw) raw else "https://$raw").toHttpUrl()
    require(url.isHttps && url.username.isEmpty() && url.password.isEmpty())
    val path = url.encodedPath
    val endpoint =
        when {
            path.endsWith("/Exchange.asmx", true) -> path
            path == "/" || path.equals("/owa", true) || path.startsWith("/owa/", true) ->
                "/EWS/Exchange.asmx"
            else -> throw IllegalArgumentException()
        }
    return url.newBuilder().encodedPath(endpoint).query(null).fragment(null).build()
}

private fun String.escaped() =
    replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")

private const val NS = "http://schemas.microsoft.com/exchange/services/2006"

private fun Element.elements(name: String): List<Element> {
    val nodes = getElementsByTagNameNS("*", name)
    return List(nodes.length) { nodes.item(it) as Element }
}

private fun Element.value(name: String) = elements(name).firstOrNull()?.textContent.orEmpty().trim()

internal fun exchangeResponse(xml: String): Element {
    if (
        xml.contains("<!DOCTYPE", true) ||
            xml.contains("<!ENTITY", true) ||
            xml.contains("<html", true)
    )
        throw ProviderFailure(
            "Expected Exchange Web Services. A web login page cannot serve contact requests."
        )
    val parser =
        DocumentBuilderFactory.newInstance()
            .apply {
                isNamespaceAware = true
                isExpandEntityReferences = false
            }
            .newDocumentBuilder()
    parser.setEntityResolver { _, _ -> throw ProviderFailure("Unsupported XML reference.") }
    val root = parser.parse(InputSource(xml.reader())).documentElement
    val codes = root.elements("ResponseCode").map { it.textContent.trim() }
    if (codes.isEmpty())
        throw ProviderFailure("Unexpected Exchange response. Verify the EWS address.")
    for (code in codes) when (code) {
        "NoError",
        "ErrorNameResolutionMultipleResults",
        "ErrorNameResolutionNoResults" -> Unit
        "ErrorAccessDenied",
        "ErrorImpersonateUserDenied",
        "ErrorADUnavailable" ->
            throw ProviderFailure(
                "Exchange denied this request or the directory is unavailable. Check organization access."
            )
        "ErrorServerBusy",
        "ErrorExceededFindCountLimit" ->
            throw ProviderFailure("Exchange is busy. Narrow your search or try later.")
        "ErrorInvalidServerVersion",
        "ErrorInvalidSchemaVersionForMailboxVersion" ->
            throw ProviderFailure("The server does not support this Exchange API version.")
        else ->
            throw ProviderFailure(
                "Exchange could not complete the operation. Verify mailbox and directory permissions."
            )
    }
    return root
}

internal fun exchangePeople(root: Element): List<SpareContact> {
    val resolved = root.elements("Resolution")
    return resolved
        .ifEmpty { root.elements("Contact") }
        .mapNotNull { row ->
            val mailbox = row.elements("Mailbox").firstOrNull()
            val entries =
                row.elements("EmailAddresses")
                    .flatMap { it.elements("Entry") }
                    .map { it.textContent.trim().substringAfter(':') }
            val email =
                (listOf(mailbox?.value("EmailAddress").orEmpty()) + entries)
                    .firstOrNull { '@' in it }
                    .orEmpty()
            val numbers =
                row.elements("PhoneNumbers")
                    .flatMap { it.elements("Entry") }
                    .filter { !it.getAttribute("Key").contains("Fax") }
                    .sortedBy { it.getAttribute("Key") != "MobilePhone" }
                    .map { it.textContent.trim() }
                    .filter(String::isNotEmpty)
                    .distinct()
            val name =
                row.value("DisplayName")
                    .ifBlank { mailbox?.value("Name").orEmpty() }
                    .ifBlank { email }
                    .ifBlank { numbers.firstOrNull().orEmpty() }
            if (name.isBlank()) return@mapNotNull null
            SpareContact(
                    name = name,
                    phone = numbers.joinToString("\n"),
                    email = email,
                    nickname = row.value("Nickname"),
                    job = row.value("JobTitle"),
                    category = "Work",
                )
                .withBirthday(parseBirth(row.value("Birthday")))
                .clean()
        }
        .distinctBy { it.identity() }
}

class Exchange(private val url: HttpUrl, private val user: String, private val password: String) {
    private fun call(action: String, request: String): Element {
        require(
            url == exchangeEndpoint(url.toString()) &&
                user.isNotBlank() &&
                ':' !in user &&
                password.isNotEmpty()
        )
        val soap =
            """<s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" xmlns:m="$NS/messages" xmlns:t="$NS/types">
 <s:Header><t:RequestServerVersion Version="Exchange2013"/></s:Header><s:Body>$request</s:Body></s:Envelope>"""
        val reply =
            Providers.request(
                Request.Builder()
                    .url(url)
                    .header("SOAPAction", "\"$NS/messages/$action\"")
                    .header("Authorization", Credentials.basic(user, password, Charsets.UTF_8))
                    .post(soap.toRequestBody("text/xml; charset=utf-8".toMediaType()))
                    .build()
            )
        return exchangeResponse(reply)
    }

    fun directory(query: String): List<SpareContact> {
        require(query.trim().length in 2..256)
        val xml =
            """<m:ResolveNames ReturnFullContactData="true" SearchScope="ActiveDirectory" ContactDataShape="AllProperties">
 <m:UnresolvedEntry>${query.trim().escaped()}</m:UnresolvedEntry></m:ResolveNames>"""
        return exchangePeople(call("ResolveNames", xml))
    }

    suspend fun contacts(): List<SpareContact> {
        val contacts = mutableListOf<SpareContact>()
        var offset = 0
        val fields =
            listOf(
                    "contacts:DisplayName",
                    "contacts:PhoneNumbers",
                    "contacts:EmailAddresses",
                    "contacts:Birthday",
                    "contacts:JobTitle",
                    "contacts:Nickname",
                )
                .joinToString("") { """<t:FieldURI FieldURI="$it"/>""" }
        repeat(200) {
            currentCoroutineContext().ensureActive()
            val result =
                call(
                    "FindItem",
                    """<m:FindItem Traversal="Shallow">
 <m:ItemShape><t:BaseShape>IdOnly</t:BaseShape></m:ItemShape>
 <m:IndexedPageItemView MaxEntriesReturned="100" Offset="$offset" BasePoint="Beginning"/>
 <m:ParentFolderIds><t:DistinguishedFolderId Id="contacts"/></m:ParentFolderIds></m:FindItem>""",
                )
            val folder =
                result.elements("RootFolder").firstOrNull()
                    ?: throw ProviderFailure("EWS did not return a contacts folder.")
            val ids =
                folder.elements("Contact").map { it.elements("ItemId").first().getAttribute("Id") }
            if (ids.isNotEmpty()) {
                currentCoroutineContext().ensureActive()
                val keys = ids.joinToString("") { """<t:ItemId Id="${it.escaped()}"/>""" }
                val records =
                    call(
                        "GetItem",
                        """<m:GetItem><m:ItemShape><t:BaseShape>IdOnly</t:BaseShape>
 <t:AdditionalProperties>$fields</t:AdditionalProperties></m:ItemShape>
 <m:ItemIds>$keys</m:ItemIds></m:GetItem>""",
                    )
                contacts += exchangePeople(records)
            }
            if (!folder.getAttribute("IncludesLastItemInRange").equals("false", true))
                return contacts
            val next = folder.getAttribute("IndexedPagingOffset").toIntOrNull() ?: offset + ids.size
            if (next <= offset || next >= 10000)
                throw ProviderFailure("EWS paging stopped. Use a smaller export or search.")
            offset = next
        }
        throw ProviderFailure("Exchange did not finish paging.")
    }
}
