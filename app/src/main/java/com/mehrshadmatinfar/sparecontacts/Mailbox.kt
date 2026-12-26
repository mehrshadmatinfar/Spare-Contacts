package com.mehrshadmatinfar.sparecontacts

import android.text.Html
import java.util.Properties
import javax.mail.*
import javax.mail.internet.InternetAddress
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import okhttp3.Request
import org.json.JSONObject

internal const val MAIL_LIMIT = 20
private const val TEXT_LIMIT = 64 * 1024

data class MailItem(
    val subject: String,
    val sender: String,
    val email: String,
    val received: String,
    val body: String,
) {
    val title
        get() = subject.ifBlank { "(No subject)" }

    val author
        get() = sender.ifBlank { email }.ifBlank { "Unknown sender" }

    fun asText() = listOf(title, sender, email, received, "", body).joinToString("\n")
}

internal fun String.limitMessage() =
    if (length <= TEXT_LIMIT) this else take(TEXT_LIMIT) + "\n[Message shortened]"

internal fun graphMail(content: String): List<MailItem> {
    val items = JSONObject(content).getJSONArray("value")
    return List(minOf(MAIL_LIMIT, items.length())) { i ->
        val item = items.getJSONObject(i)
        val sender = item.optJSONObject("from")?.optJSONObject("emailAddress")
        MailItem(
            item.optString("subject"),
            sender?.optString("name").orEmpty(),
            sender?.optString("address").orEmpty(),
            item.optString("receivedDateTime"),
            item.optJSONObject("body")?.optString("content").orEmpty().limitMessage(),
        )
    }
}

suspend fun microsoftInbox(id: String, show: suspend (DeviceCode?) -> Unit): List<MailItem> {
    val token = Providers.token(id, "Mail.Read", show)
    val url =
        "https://graph.microsoft.com/v1.0/me/mailFolders/inbox/messages?\$top=$MAIL_LIMIT&\$select=subject,from,receivedDateTime,body&\$orderby=receivedDateTime%20desc"
    return graphMail(
        Providers.request(
            Request.Builder()
                .url(url)
                .header("Authorization", "Bearer $token")
                .header("Prefer", "outlook.body-content-type=\"text\"")
                .build()
        )
    )
}

internal fun Part.messageText(depth: Int = 0): String {
    if (depth > 6 || Part.ATTACHMENT.equals(disposition, true) || fileName != null) return ""
    if (isMimeType("multipart/*")) {
        val parts = content as? Multipart ?: return ""
        val candidates =
            (0 until minOf(32, parts.count))
                .map { parts.getBodyPart(it) }
                .sortedBy { !it.isMimeType("text/plain") }
        for (part in candidates) {
            val value = part.messageText(depth + 1)
            if (value.isNotBlank()) return value
        }
        return ""
    }
    if (!isMimeType("text/plain") && !isMimeType("text/html")) return ""
    if (size > 1024 * 1024) return "[Large body omitted]"
    val text = (content as? String).orEmpty().limitMessage()
    // Convert to inert text. Never render a WebView or load external resources.
    return if (isMimeType("text/html")) Html.fromHtml(text, Html.FROM_HTML_MODE_COMPACT).toString()
    else text
}

internal fun imapOptions() =
    Properties().apply {
        setProperty("mail.imaps.ssl.enable", "true")
        setProperty("mail.imaps.ssl.checkserveridentity", "true")
        setProperty("mail.imaps.connectiontimeout", "12000")
        setProperty("mail.imaps.timeout", "20000")
        setProperty("mail.imaps.writetimeout", "20000")
        setProperty("mail.imaps.peek", "true")
        setProperty("mail.imaps.ssl.protocols", "TLSv1.2")
    }

suspend fun imapInbox(host: String, port: Int, user: String, password: String): List<MailItem> {
    require(
        host.matches(Regex("[A-Za-z0-9.-]{1,253}")) &&
            port in 1..65535 &&
            user.isNotBlank() &&
            password.isNotEmpty()
    )
    val store = Session.getInstance(imapOptions()).getStore("imaps")
    try {
        store.connect(host, port, user, password)
        val inbox = store.getFolder("INBOX")
        inbox.open(Folder.READ_ONLY)
        try {
            val total = inbox.messageCount
            if (total == 0) return emptyList()
            val batch = inbox.getMessages(maxOf(1, total - MAIL_LIMIT + 1), total)
            inbox.fetch(
                batch,
                FetchProfile().apply {
                    add(FetchProfile.Item.ENVELOPE)
                    add(FetchProfile.Item.SIZE)
                },
            )
            return batch.reversed().map { message ->
                currentCoroutineContext().ensureActive()
                val sender = message.from?.firstOrNull() as? InternetAddress
                val body =
                    try {
                        message.messageText().ifBlank { "[No text content]" }
                    } catch (_: java.io.UnsupportedEncodingException) {
                        "[Unsupported text encoding]"
                    }
                MailItem(
                    message.subject.orEmpty(),
                    sender?.personal.orEmpty(),
                    sender?.address.orEmpty(),
                    message.receivedDate?.toInstant()?.toString().orEmpty(),
                    body,
                )
            }
        } finally {
            if (inbox.isOpen) inbox.close(false)
        }
    } finally {
        if (store.isConnected) store.close()
    }
}
