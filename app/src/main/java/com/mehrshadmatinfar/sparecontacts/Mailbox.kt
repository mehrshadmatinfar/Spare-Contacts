package com.mehrshadmatinfar.sparecontacts

import com.mehrshadmatinfar.sparecontacts.data.SpareContact
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody

// Contact-only subset of MS-ASWBXML. High byte is the code page, low byte is the tag.
internal data class ElementTag(
    val tag: Int,
    val text: String = "",
    val children: List<ElementTag> = emptyList(),
) {
    fun first(code: Int) = children.firstOrNull { it.tag == code }

    fun value(code: Int) = first(code)?.text.orEmpty().trim()

    fun all(code: Int) = children.filter { it.tag == code }

    fun checkStatus(code: Int) {
        val status =
            value(code).toIntOrNull()
                ?: throw ProviderFailure("ActiveSync missing status. Check protocol version.")
        if (status != 1)
            throw ProviderFailure(
                when (status) {
                    142,
                    143,
                    144,
                    145,
                    146 ->
                        "ActiveSync status $status. Device policy or provisioning required. Use the approved client."
                    else ->
                        "ActiveSync status $status. Check server policy, selected version and command support."
                }
            )
    }
}

internal fun node(code: Int, vararg items: ElementTag) = ElementTag(code, children = items.toList())

internal fun encodeTags(root: ElementTag): ByteArray {
    val out = ByteArrayOutputStream()
    out.write(byteArrayOf(3, 1, 106, 0))
    var page = 0
    fun emit(item: ElementTag) {
        val next = item.tag shr 8
        if (page != next) {
            out.write(0)
            out.write(next)
            page = next
        }
        val content = item.text.isNotEmpty() || item.children.isNotEmpty()
        out.write((item.tag and 63) or (if (content) 64 else 0))
        if (item.text.isNotEmpty()) {
            require('\u0000' !in item.text)
            out.write(3)
            out.write(item.text.toByteArray())
            out.write(0)
        }
        item.children.forEach(::emit)
        if (content) out.write(1)
    }
    emit(root)
    return out.toByteArray()
}

internal fun decodeTags(data: ByteArray): ElementTag {
    var index = 0
    var page = 0
    var nodes = 0
    fun byte(): Int {
        require(index < data.size)
        return data[index++].toInt() and 255
    }
    fun length(): Int {
        var n = 0
        repeat(4) {
            val b = byte()
            n = (n shl 7) or (b and 127)
            if (b < 128) return n
        }
        throw ProviderFailure("Invalid ActiveSync length.")
    }
    require(byte() == 3 && length() == 1 && length() == 106 && length() == 0)
    fun token(): Int {
        var b = byte()
        while (b == 0) {
            page = byte()
            b = byte()
        }
        return b
    }
    fun read(start: Int, depth: Int): ElementTag {
        require(depth <= 24 && ++nodes <= 100000 && start in 5..127 && (start and 63) >= 5)
        val code = page * 256 + (start and 63)
        if (start and 64 == 0) return ElementTag(code)
        val children = mutableListOf<ElementTag>()
        val text = StringBuilder()
        while (true) {
            when (val tag = token()) {
                1 -> return ElementTag(code, text.toString(), children)
                3 -> {
                    val from = index
                    while (byte() != 0) {}
                    text.append(data.decodeToString(from, index - 1))
                }
                195 -> {
                    val size = length()
                    require(size <= data.size - index)
                    index += size
                } // Ignore opaque data.
                else -> children += read(tag, depth + 1)
            }
        }
    }
    val result = read(token(), 0)
    require(index == data.size)
    return result
}

internal fun activeEndpoint(raw: String): HttpUrl {
    val suffix = "/Microsoft-Server-ActiveSync"
    val address = raw.substringBefore('?').substringBefore('#').trimEnd('/')
    val base = if (address.endsWith(suffix, true)) address.dropLast(suffix.length) else raw
    return exchangeEndpoint(base).newBuilder().encodedPath(suffix).build()
}

internal fun galRequest(term: String): ElementTag {
    require(term.trim().length in 2..256)
    return node(
        0xf05,
        node(
            0xf07,
            ElementTag(0xf08, "GAL"),
            ElementTag(0xf09, term.trim()),
            node(0xf0a, ElementTag(0xf0b, "0-99")),
        ),
    )
}

internal fun galResults(root: ElementTag): List<SpareContact> {
    require(root.tag == 0xf05)
    root.checkStatus(0xf0c)
    val store = requireNotNull(root.first(0xf0d)?.first(0xf07))
    store.checkStatus(0xf0c)
    return store.all(0xf0e).mapNotNull { result ->
        val p = result.first(0xf0f) ?: return@mapNotNull null
        val email = p.value(0x100f)
        val name = p.value(0x1005).ifBlank { email }
        if (name.isBlank()) return@mapNotNull null
        SpareContact(
                name = name,
                email = email,
                nickname = p.value(0x100a),
                job = p.value(0x1008),
                category = "Work",
                phone = listOf(0x100e, 0x1006, 0x100d).map(p::value).distinct().joinToString("\n"),
            )
            .clean()
    }
}

internal fun activeContact(p: ElementTag): SpareContact? {
    val email =
        listOf(0x11b, 0x11c, 0x11d)
            .map(p::value)
            .firstOrNull { it.isNotBlank() }
            .orEmpty()
            .substringAfterLast('<')
            .substringBefore('>')
    val phones =
        listOf(0x12b, 0x113, 0x127, 0x10c, 0x120)
            .map(p::value)
            .filter { it.isNotBlank() }
            .distinct()
    val name =
        listOf(p.value(0x11f), p.value(0x129))
            .joinToString(" ")
            .trim()
            .ifBlank { p.value(0x11e) }
            .ifBlank { email }
            .ifBlank { phones.firstOrNull().orEmpty() }
    if (name.isEmpty()) return null
    return SpareContact(
            name = name,
            email = email,
            phone = phones.joinToString("\n"),
            job = p.value(0x128),
            nickname = p.value(0x13d),
            category = "Work",
        )
        .withBirthday(parseBirth(p.value(0x108)))
        .clean()
}

// Only a Sync continuation can acknowledge "no changes" with an empty 200.
// Do not treat an empty initial response or a web sign-in page as an empty book.
internal fun ContactResponse.activePayload(command: String, continuation: Boolean): ElementTag? {
    val format =
        when (mime) {
            "application/vnd.ms-sync.wbxml" -> "WBXML"
            "text/html",
            "application/xhtml+xml" -> "HTML"
            "application/xml",
            "text/xml" -> "XML"
            null,
            "" -> "unspecified"
            "application/octet-stream" -> "binary"
            else -> "other"
        }
    if (
        status == 200 &&
            command == "Sync" &&
            continuation &&
            bytes.isEmpty() &&
            format in setOf("unspecified", "WBXML", "binary")
    )
        return null
    if (status == 200 && bytes.firstOrNull() == 3.toByte()) {
        try {
            return decodeTags(bytes)
        } catch (_: IllegalArgumentException) {
            /* report only safe metadata */
        }
    }
    val step = if (command != "Sync") command else if (continuation) "Sync page" else "Initial Sync"
    val hint =
        if (format == "HTML") "Check web sign-in requirements."
        else "Try Directory search for coworkers."
    throw ProviderFailure("$step · HTTP $status · $format · ${bytes.size} bytes. $hint")
}

internal class ActiveContacts(
    private val url: HttpUrl,
    private val email: String,
    private val username: String,
    private val secret: String,
    private val device: String,
    private val version: String,
    private val send: (Request) -> ContactResponse = { Providers.response(it) },
) {
    private suspend fun call(
        command: String,
        body: ElementTag,
        continuation: Boolean = false,
    ): ElementTag? {
        currentCoroutineContext().ensureActive()
        require(
            url.isHttps &&
                version in listOf("14.1", "12.1", "16.1") &&
                username.isNotBlank() &&
                ':' !in username &&
                secret.isNotBlank()
        )
        val path =
            url.newBuilder()
                .addQueryParameter("Cmd", command)
                .addQueryParameter("User", email)
                .addQueryParameter("DeviceId", device)
                .addQueryParameter("DeviceType", "SpareContacts")
                .build()
        val request =
            Request.Builder()
                .url(path)
                .header("Authorization", Credentials.basic(username, secret, Charsets.UTF_8))
                .header("MS-ASProtocolVersion", version)
                .header("User-Agent", "SpareContacts/" + BuildConfig.VERSION_NAME)
                .post(encodeTags(body).toRequestBody("application/vnd.ms-sync.wbxml".toMediaType()))
                .build()
        return send(request).activePayload(command, continuation)
    }

    suspend fun search(term: String) = galResults(requireNotNull(call("Search", galRequest(term))))

    suspend fun contacts(): List<SpareContact> {
        val folders = requireNotNull(call("FolderSync", node(0x716, ElementTag(0x712, "0"))))
        folders.checkStatus(0x70c)
        val folder =
            folders.first(0x70e)?.all(0x70f)?.firstOrNull { it.value(0x70a) == "9" }?.value(0x708)
        if (folder.isNullOrBlank())
            throw ProviderFailure(
                "ActiveSync has no default Contacts folder. Try Directory search."
            )
        val results = linkedMapOf<String, SpareContact>()
        var key = "0"
        repeat(202) {
            val fields = mutableListOf(ElementTag(11, key), ElementTag(18, folder))
            if (key != "0") {
                fields += ElementTag(19, "1")
                fields += ElementTag(21, "50")
            }
            val response =
                call("Sync", node(5, node(28, node(15, *fields.toTypedArray()))), key != "0")
                    ?: return results.values.toList()
            if (response.first(14) != null) response.checkStatus(14)
            val collection = requireNotNull(response.first(28)?.first(15))
            collection.checkStatus(14)
            val initial = key == "0"
            key = collection.value(11)
            require(key.isNotBlank() && key != "0")
            for (change in collection.first(22)?.children.orEmpty()) {
                val id = change.value(13)
                if (change.tag == 9) results.remove(id)
                if (change.tag in 7..8)
                    change.first(29)?.let { activeContact(it) }?.let { results[id] = it }
            }
            if (!initial && collection.first(20) == null) return results.values.toList()
            if (results.size >= 10000)
                throw ProviderFailure("Contact import exceeds the 10,000 entry limit.")
        }
        throw ProviderFailure("ActiveSync did not finish paging. Try a smaller export.")
    }
}
