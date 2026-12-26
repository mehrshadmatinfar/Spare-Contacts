package com.mehrshadmatinfar.sparecontacts

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mehrshadmatinfar.sparecontacts.data.SpareContact
import kotlinx.coroutines.*

private enum class Service(
    val title: String,
    val icon: ImageVector,
    val tint: Color,
    val host: String = "",
) {
    Google("Google", Icons.Rounded.AlternateEmail, Color(0xffbd3933), "imap.gmail.com"),
    Microsoft("Outlook, Hotmail and Live", Icons.Rounded.Inbox, Color(0xff1766b8)),
    Yahoo("Yahoo", Icons.Rounded.Mail, Color(0xff7639ae), "imap.mail.yahoo.com"),
    Exchange("Exchange and Office 365", Icons.Rounded.Business, Color(0xff047988)),
    Other("Other", Icons.Rounded.Dns, Color(0xff52667b)),
}

@Composable
private fun ServiceIcon(service: Service) {
    Icon(
        service.icon,
        null,
        Modifier.size(44.dp).background(service.tint, RoundedCornerShape(14.dp)).padding(10.dp),
        tint = Color.White,
    )
}

@Composable
fun MailPage(vm: Book) {
    var provider by remember { mutableStateOf<Service?>(null) }
    val service = provider
    if (service == null) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = 24.dp)) {
            item {
                Icon(
                    Icons.Rounded.MarkEmailRead,
                    null,
                    Modifier.padding(8.dp).size(46.dp),
                    tint = colors.primary,
                )
                Text(
                    "Set up email",
                    style = type.headlineLarge,
                    modifier = Modifier.padding(top = 14.dp, start = 8.dp),
                )
                Text(
                    "Connect here without adding an Android account.",
                    style = type.bodyMedium,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.padding(start = 8.dp, top = 8.dp, bottom = 28.dp),
                )
            }
            items(Service.entries) { item ->
                HorizontalDivider(color = colors.outlineVariant)
                Row(
                    Modifier.fillMaxWidth()
                        .clickable { provider = item }
                        .padding(horizontal = 8.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    ServiceIcon(item)
                    Column(Modifier.weight(1f)) {
                        Text(item.title, style = type.titleMedium)
                        if (item == Service.Exchange)
                            Text(
                                "Directory, contacts and inbox",
                                style = type.bodySmall,
                                color = colors.onSurfaceVariant,
                            )
                        if (item == Service.Other)
                            Text(
                                "Secure IMAP",
                                style = type.bodySmall,
                                color = colors.onSurfaceVariant,
                            )
                    }
                    Icon(Icons.Rounded.ChevronRight, null, tint = colors.onSurfaceVariant)
                }
            }
            item {
                HorizontalDivider(color = colors.outlineVariant)
                Text(
                    "Connection errors are available in Settings → Connection log.",
                    modifier = Modifier.padding(12.dp),
                    style = type.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
        }
    } else key(service) { Account(vm, service) { provider = null } }
}

@Composable
private fun Account(vm: Book, service: Service, close: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var address by remember { mutableStateOf("") }
    var server by remember { mutableStateOf(service.host) }
    var port by remember { mutableStateOf("993") }
    var user by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var clientId by remember {
        mutableStateOf(context.settings.getString("clientId", "").orEmpty())
    }
    var config by remember { mutableStateOf(false) }
    var online by remember { mutableStateOf(service == Service.Microsoft) }
    var action by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }
    var messages by remember { mutableStateOf<List<MailItem>?>(null) }
    var detail by remember { mutableStateOf<MailItem?>(null) }
    var matches by remember { mutableStateOf<List<SpareContact>?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }
    var code by remember { mutableStateOf<DeviceCode?>(null) }
    val endpoint = remember(server) { runCatching { exchangeEndpoint(server) }.getOrNull() }
    val localExchange = service == Service.Exchange && !online
    val directory = localExchange && action == 0
    val label =
        when {
            directory -> "Search directory"
            localExchange && action == 1 -> "Get contacts"
            online -> "Sign in with Microsoft"
            else -> "Download inbox"
        }
    fun back() {
        when {
            job != null -> job?.cancel()
            detail != null -> detail = null
            messages != null -> messages = null
            matches != null -> matches = null
            config -> {
                password = ""
                config = false
            }
            else -> close()
        }
    }
    BackHandler { back() }
    fun connect() {
        val name = service.name
        val login = user.trim().ifBlank { address.trim() }
        val secret = password
        val target = server.trim()
        val number = port.toIntOrNull() ?: 0
        val term = query.trim()
        val mode = action
        val ms = online
        val ews = localExchange
        val id = clientId.trim()
        password = ""
        job =
            scope.launch {
                try {
                    if (ms) context.settings.edit().putString("clientId", id).apply()
                    if (ews) {
                        val exchange = Exchange(requireNotNull(endpoint), login, secret)
                        when (mode) {
                            0 -> matches = withContext(Dispatchers.IO) { exchange.directory(term) }
                            1 -> matches = withContext(Dispatchers.IO) { exchange.contacts() }
                            else -> messages = withContext(Dispatchers.IO) { exchange.inbox() }
                        }
                    } else
                        messages =
                            withContext(Dispatchers.IO) {
                                if (ms)
                                    microsoftInbox(id) {
                                        withContext(Dispatchers.Main) { code = it }
                                    }
                                else imapInbox(target, number, login, secret)
                            }
                    context.record(name, "Connected")
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    val text = diagnostic(e)
                    vm.error = text
                    context.record(name, text)
                } finally {
                    code = null
                    job = null
                }
            }
    }
    Column(Modifier.fillMaxSize().imePadding()) {
        Row(
            Modifier.fillMaxWidth().padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(::back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
            ServiceIcon(service)
            Spacer(Modifier.weight(1f))
            TextButton({
                job?.cancel()
                password = ""
                close()
            }) {
                Text("Close")
            }
        }
        val current = detail
        val list = messages
        val people = matches
        when {
            current != null -> ReadMessage(vm, current)
            list != null -> Inbox(list) { detail = it }
            people != null -> DirectoryResult(vm, people, directory, ::back)
            job != null ->
                Column(
                    Modifier.verticalScroll(rememberScrollState()).padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    val device = code
                    if (device == null) Text("Connecting…")
                    else {
                        Text(
                            "Use this code on Microsoft’s sign-in page. Approve Mail.Read and return here."
                        )
                        SelectionContainer { Text(device.code, style = type.headlineLarge) }
                        Button({ context.open(device.url) }) { Text("Sign in with Microsoft") }
                    }
                    TextButton({ job?.cancel() }) { Text("Cancel") }
                }
            !config ->
                Column(
                    Modifier.verticalScroll(rememberScrollState()).padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(22.dp),
                ) {
                    Text("Enter your email address", style = type.headlineLarge)
                    OutlinedTextField(
                        address,
                        { address = it.trim() },
                        Modifier.fillMaxWidth(),
                        singleLine = true,
                        shape = CircleShape,
                        label = { Text("Email") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    )
                    Button(
                        {
                            config = true
                            user = address
                        },
                        Modifier.align(Alignment.End),
                        enabled = android.util.Patterns.EMAIL_ADDRESS.matcher(address).matches(),
                    ) {
                        Text("Next")
                    }
                }
            else ->
                Column(
                    Modifier.fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(bottom = 22.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(service.title, style = type.headlineSmall)
                    Text(address, style = type.bodyMedium, color = colors.onSurfaceVariant)
                    if (service == Service.Exchange)
                        Choices(listOf("Work server", "Microsoft 365"), if (online) 1 else 0) {
                            online = it == 1
                            password = ""
                        }
                    when {
                        online -> {
                            Text(
                                "Use a Microsoft public client ID with Mail.Read. Select your mailbox on Microsoft’s sign-in page.",
                                style = type.bodyMedium,
                            )
                            Field("Application (client) ID", clientId) { clientId = it }
                            TextButton({
                                context.open("$PROJECT/blob/main/docs/ARCHITECTURE.md")
                            }) {
                                Text("Registration guide")
                            }
                        }
                        localExchange -> {
                            Choices(listOf("Directory", "Contacts", "Inbox"), action) {
                                action = it
                            }
                            if (directory) {
                                Field("Name, alias or email", query) { query = it }
                                Text(
                                    "Search your organization’s directory with at least two characters. Review up to 100 matches before saving.",
                                    style = type.bodySmall,
                                )
                            } else if (action == 1)
                                Text(
                                    "Read up to 100 personal contacts from your default Exchange folder.",
                                    style = type.bodySmall,
                                )
                            Field("OWA or EWS address", server, KeyboardType.Uri) {
                                server = it.trim()
                                password = ""
                            }
                            Text(
                                if (endpoint != null) "Connect to $endpoint"
                                else
                                    "Paste your HTTPS webmail address. Verify the EWS server before entering credentials.",
                                color = colors.primary,
                                style = type.bodyMedium,
                            )
                            Field("Username or DOMAIN\\user", user) { user = it }
                            Secret("Exchange password", password) { password = it }
                            Text(
                                "Requires Exchange Web Services with Basic authentication over HTTPS. A browser-only sign-in or Windows authentication requires help from your administrator.",
                                style = type.bodySmall,
                            )
                        }
                        else -> {
                            if (service == Service.Other) {
                                Field("IMAP hostname", server, KeyboardType.Uri) {
                                    server = it.trim()
                                    password = ""
                                }
                                Field("TLS port", port, KeyboardType.Number) {
                                    port = it.latinDigits()
                                }
                                Field("Username", user) { user = it }
                            } else Text("IMAP over TLS · $server · $port", color = colors.primary)
                            Secret("App password", password) { password = it }
                            Text(
                                "Use a provider-issued app password with IMAP enabled. OAuth-only accounts cannot sign in with this method.",
                                style = type.bodySmall,
                            )
                        }
                    }
                    if (!localExchange || action == 2)
                        Text(
                            "Read the latest $MAIL_LIMIT inbox messages as text. Save individual messages to a file. No attachments.",
                            style = type.bodyMedium,
                        )
                    Text(
                        "Passwords and messages are kept out of backups and logs. Leaving Email clears this session.",
                        style = type.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                    val ready =
                        when {
                            online -> clientId.isNotBlank()
                            localExchange ->
                                endpoint != null &&
                                    password.isNotEmpty() &&
                                    (!directory || query.trim().length in 2..256)
                            else ->
                                server.isNotBlank() &&
                                    port.toIntOrNull() in 1..65535 &&
                                    password.isNotEmpty()
                        }
                    Button(::connect, Modifier.fillMaxWidth(), enabled = ready) { Text(label) }
                }
        }
    }
}

@Composable
private fun DirectoryResult(vm: Book, people: List<SpareContact>, work: Boolean, back: () -> Unit) {
    var filter by remember { mutableStateOf("") }
    val rows = remember(people, filter) { people.filter { it.matchesSearch(filter) } }
    Column(Modifier.fillMaxSize()) {
        Text(if (work) "Directory" else "Your contacts", style = type.headlineMedium)
        if (people.isEmpty()) {
            Empty(
                "No results",
                "Try a different name or email address.",
                Icons.Rounded.Search,
                "Back",
                back,
            )
            return
        }
        Field("Search these results", filter) { filter = it }
        TextButton({ vm.review(rows) }, enabled = rows.isNotEmpty()) {
            Text("Review ${rows.size} for import")
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(rows) { person ->
                Panel {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Avatar(person)
                        Column(Modifier.weight(1f)) {
                            Text(person.name, style = type.titleMedium)
                            if (person.job.isNotBlank()) Text(person.job, style = type.bodyMedium)
                        }
                        IconButton({ vm.review(listOf(person)) }) {
                            Icon(
                                Icons.Rounded.PersonAddAlt1,
                                "Review contact",
                                tint = colors.primary,
                            )
                        }
                    }
                    SelectionContainer {
                        Text(
                            listOf(person.email, person.phone)
                                .filter { it.isNotBlank() }
                                .joinToString("\n"),
                            color = colors.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Inbox(list: List<MailItem>, open: (MailItem) -> Unit) {
    LazyColumn(Modifier.fillMaxSize()) {
        item { Text("Inbox", style = type.headlineMedium, modifier = Modifier.padding(8.dp)) }
        if (list.isEmpty())
            item { Empty("No messages", "This inbox has no recent messages.", Icons.Rounded.Inbox) }
        items(list) { message ->
            Column(
                Modifier.fillMaxWidth().clickable { open(message) }.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    message.author,
                    style = type.titleMedium,
                    color = colors.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    message.title,
                    style = type.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(message.received, style = type.bodySmall, color = colors.onSurfaceVariant)
            }
            HorizontalDivider()
        }
    }
}

@Composable
private fun ReadMessage(vm: Book, message: MailItem) {
    val context = LocalContext.current
    val save =
        rememberLauncherForActivityResult(CreateDocument("text/plain")) { uri ->
            if (uri != null)
                vm.runTask("Unable to save this message.") {
                    withContext(Dispatchers.IO) {
                        requireNotNull(context.contentResolver.openOutputStream(uri)).use {
                            it.write(message.asText().toByteArray())
                        }
                    }
                    context.toast("Saved message")
                }
        }
    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(message.title, style = type.headlineSmall)
        Text(message.author, style = type.titleMedium)
        if (message.email.isNotBlank()) Text(message.email, color = colors.primary)
        Text(message.received, style = type.bodySmall)
        Row {
            TextButton({ save.launch("message.txt") }) { Text("Save text") }
            if ('@' in message.email)
                TextButton({
                    vm.review(listOf(SpareContact(name = message.author, email = message.email)))
                }) {
                    Text("Save sender")
                }
        }
        HorizontalDivider()
        SelectionContainer { Text(message.body) }
    }
}
