package com.mehrshadmatinfar.sparecontacts

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mehrshadmatinfar.sparecontacts.data.SpareContact
import java.util.UUID
import kotlinx.coroutines.*
import okhttp3.HttpUrl.Companion.toHttpUrl

fun Context.copyLog() {
    val log = settings.getString("log", "").orEmpty()
    if (log.isBlank()) return toast("No entries yet.")
    getSystemService(ClipboardManager::class.java)
        ?.setPrimaryClip(ClipData.newPlainText("Spare Contacts", log))
    toast("Connection log copied")
}

private enum class Method(val title: String, val detail: String) {
    Active("ActiveSync", "Mobile Exchange · Directory or personal contacts"),
    Ews("Exchange Web Services", "Work server · Directory or personal contacts"),
    Graph("Microsoft Graph", "Microsoft 365 · Sign in with Microsoft"),
    Dav("CardDAV", "HTTPS address book collection"),
}

private fun Context.deviceId(): String {
    val existing = settings.getString("deviceId", null)
    if (existing != null) return existing
    val fresh = UUID.randomUUID().toString().replace("-", "")
    settings.edit().putString("deviceId", fresh).apply()
    return fresh
}

@Composable
fun MailPage(vm: Book) {
    val ctx = LocalContext.current
    val all by vm.people.collectAsStateWithLifecycle()
    val saved = remember(all) { all.filter { it.company } }
    var method by remember { mutableStateOf<Method?>(null) }
    var accounts by remember { mutableStateOf(false) }
    if (accounts) {
        AccountDirectory(vm, saved) { accounts = false }
        return
    }
    val chosen = method
    if (chosen == null) {
        val last = ctx.settings.getString("lastCategory", "Work") ?: "Work"
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Directory", style = type.headlineLarge)
            Panel {
                Option(
                    Icons.Rounded.Business,
                    "Company contacts",
                    "${saved.size} saved · Browse offline",
                ) {
                    vm.companyDirectory(true)
                }
            }
            val count = saved.count { it.category.equals(last, true) }
            if (count > 0)
                Panel {
                    Option(Icons.Rounded.Folder, "$last · $count saved", "View company category") {
                        vm.openCategory(saved.first { it.category.equals(last, true) }.category)
                    }
                }
            Text(
                "Choose a contact service approved by your organization. Only the selected method will be used.",
                style = type.bodyMedium,
                color = colors.onSurfaceVariant,
            )
            Panel {
                Option(
                    Icons.Rounded.AccountCircle,
                    "Android account directory",
                    "Use a connected account without signing in again",
                ) {
                    accounts = true
                }
                HorizontalDivider()
                for (choice in Method.entries) {
                    Option(
                        when (choice) {
                            Method.Active -> Icons.Rounded.Sync
                            Method.Ews -> Icons.Rounded.Business
                            Method.Graph -> Icons.Rounded.Cloud
                            Method.Dav -> Icons.Rounded.Dns
                        },
                        choice.title,
                        choice.detail,
                    ) {
                        method = choice
                    }
                    if (choice != Method.Dav) HorizontalDivider()
                }
            }
            Panel {
                Option(
                    Icons.Rounded.FolderOpen,
                    "Other sources",
                    "Google Contacts, vCard, CSV or backup",
                ) {
                    vm.importing = true
                }
            }
            LogActions()
        }
    } else key(chosen) { ConnectDirectory(vm, chosen, saved) { method = null } }
}

private fun Book.openCategory(value: String) {
    companyDirectory(true, value)
}

@Composable
internal fun LogActions() {
    val ctx = LocalContext.current
    TextButton({ ctx.copyLog() }) {
        Icon(Icons.Rounded.ContentCopy, null)
        Spacer(Modifier.width(8.dp))
        Text("Copy connection log")
    }
}

@Composable
private fun ConnectDirectory(
    vm: Book,
    method: Method,
    saved: List<SpareContact>,
    exit: () -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val graph = method == Method.Graph
    val active = method == Method.Active
    val dav = method == Method.Dav
    var mode by remember { mutableIntStateOf(if (dav) 1 else 0) }
    val search = mode == 0
    var version by remember { mutableIntStateOf(0) }
    val versions = listOf("14.1", "12.1", "16.1")
    val protocol = versions[version]
    var term by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var login by remember { mutableStateOf("") }
    var server by remember { mutableStateOf("") }
    var secret by remember { mutableStateOf("") }
    var clientId by remember { mutableStateOf(ctx.settings.getString("clientId", "").orEmpty()) }
    var job by remember { mutableStateOf<Job?>(null) }
    var deviceCode by remember { mutableStateOf<DeviceCode?>(null) }
    var status by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<SpareContact>?>(null) }
    var category by remember {
        mutableStateOf(ctx.settings.getString("lastCategory", "Work") ?: "Work")
    }
    val vault = remember { CompanyVault(ctx, method.name) }
    var stored by remember { mutableStateOf<CompanyAccount?>(null) }
    var rememberLogin by remember { mutableStateOf(false) }
    var unavailable by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(!graph) }
    LaunchedEffect(method) {
        if (!graph) {
            val loaded = withContext(Dispatchers.IO) { runCatching { vault.load() } }
            unavailable = loaded.isFailure
            loaded.getOrNull()?.let {
                server = it.endpoint
                email = it.email
                login = it.login
                version = versions.indexOf(it.protocol).coerceAtLeast(0)
                stored = it
            }
            loading = false
        }
    }
    fun forget() {
        loading = true
        scope.launch {
            val removed = withContext(Dispatchers.IO) { runCatching { vault.forget() }.isSuccess }
            stored = null
            secret = ""
            server = ""
            email = ""
            login = ""
            rememberLogin = false
            unavailable = !removed
            status =
                if (removed) "Account forgotten. Saved contacts are unchanged."
                else "Could not remove the account key. Try again."
            loading = false
        }
    }
    val endpoint =
        remember(server) {
            runCatching {
                    when (method) {
                        Method.Graph -> null
                        Method.Active -> activeEndpoint(server)
                        Method.Ews -> exchangeEndpoint(server)
                        Method.Dav ->
                            server.toHttpUrl().also {
                                require(
                                    it.isHttps &&
                                        it.username.isBlank() &&
                                        it.password.isBlank() &&
                                        it.query == null &&
                                        it.fragment == null
                                )
                            }
                    }
                }
                .getOrNull()
        }
    fun back() {
        if (job != null) job?.cancel()
        else if (results != null) results = null
        else {
            secret = ""
            exit()
        }
    }
    BackHandler { back() }
    fun connect() {
        if (job != null) return
        val savedAccount = stored
        if (savedAccount != null && savedAccount.endpoint != endpoint?.toString()) return
        val password = savedAccount?.password ?: secret
        secret = ""
        val op =
            when {
                search -> "Directory search"
                mode == 2 -> "Organization"
                else -> "Personal contacts"
            }
        val label = method.title + (if (active) " $protocol" else "") + " · " + op
        val address = email.trim()
        val username = login.trim().ifBlank { address }
        val name = term.trim()
        val appId = clientId.trim()
        val started = android.os.SystemClock.elapsedRealtime()
        fun record(message: String) {
            val elapsed = android.os.SystemClock.elapsedRealtime() - started
            ctx.record(label, "$message · $elapsed ms")
        }
        status = ""
        job =
            scope.launch {
                try {
                    val list =
                        withContext(Dispatchers.IO) {
                            when (method) {
                                Method.Active -> {
                                    val source =
                                        ActiveContacts(
                                            requireNotNull(endpoint),
                                            address,
                                            username,
                                            password,
                                            ctx.deviceId(),
                                            protocol,
                                        )
                                    if (search) source.search(name) else source.contacts()
                                }
                                Method.Ews -> {
                                    val source =
                                        Exchange(requireNotNull(endpoint), username, password)
                                    if (search) source.directory(name) else source.contacts()
                                }
                                Method.Graph -> {
                                    val permission =
                                        if (mode == 1) "Contacts.Read" else "User.ReadBasic.All"
                                    val token =
                                        Providers.token(appId, permission) {
                                            withContext(Dispatchers.Main) { deviceCode = it }
                                        }
                                    Providers.graph(token, mode != 1, if (search) name else "")
                                }
                                Method.Dav ->
                                    Providers.cardDav(
                                        requireNotNull(endpoint).toString(),
                                        username,
                                        password,
                                    )
                            }.distinctBy { it.saveKey() }
                        }
                    if (
                        !graph &&
                            (rememberLogin ||
                                (active &&
                                    savedAccount != null &&
                                    savedAccount.protocol != protocol))
                    ) {
                        val account =
                            CompanyAccount(
                                requireNotNull(endpoint).toString(),
                                address,
                                login.trim(),
                                password,
                                protocol,
                            )
                        val ok =
                            withContext(Dispatchers.IO) {
                                runCatching { vault.save(account) }.isSuccess
                            }
                        if (ok) {
                            stored = account
                            rememberLogin = false
                            ctx.toast("Account saved on this device")
                        } else {
                            vm.error =
                                "Connected, but secure storage was unavailable. The new login was not saved."
                        }
                    }
                    results = list
                    status = "Received ${list.size} contacts"
                    record(status)
                } catch (e: CancellationException) {
                    record("Cancelled")
                    throw e
                } catch (e: Exception) {
                    status = diagnostic(e)
                    record(status)
                } finally {
                    deviceCode = null
                    job = null
                }
            }
    }
    val ready =
        (!search || term.trim().length in 2..256) &&
            if (graph) clientId.isNotBlank()
            else
                endpoint != null &&
                    (stored != null || secret.isNotBlank()) &&
                    (email.isNotBlank() || login.isNotBlank()) &&
                    (!active || '@' in email)
    Column(Modifier.fillMaxSize().imePadding()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextButton(::back) {
                Text(if (job != null) "Cancel" else if (results != null) "Back" else "Methods")
            }
            Text(
                method.title,
                style = type.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            IconButton({ ctx.copyLog() }) { Icon(Icons.Rounded.ContentCopy, "Copy log") }
        }
        val rows = results
        when {
            loading -> LinearProgressIndicator(Modifier.fillMaxWidth())
            job != null ->
                Column(
                    Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    val code = deviceCode
                    if (code == null) Text("Connecting…")
                    else {
                        Text(
                            "Confirm the requested contact permission on Microsoft’s sign-in page."
                        )
                        SelectionContainer { Text(code.code, style = type.headlineLarge) }
                        Button({ ctx.open(code.url) }) { Text("Sign in with Microsoft") }
                    }
                }
            rows != null -> Results(vm, rows, saved, category, { category = it }, search, ::back)
            else ->
                Column(
                    Modifier.fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(bottom = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (!dav)
                        Choices(
                            if (graph) listOf("Search", "Personal", "Organization")
                            else listOf("Directory", "Personal contacts"),
                            mode,
                        ) {
                            mode = it
                            status = ""
                        }
                    if (active) {
                        Text("Protocol version", style = type.labelMedium)
                        Choices(versions, version) {
                            version = it
                            status = ""
                        }
                    }
                    if (search) {
                        Field("Name, alias or email", term) { term = it }
                        Text(
                            "Search up to 100 matches. Save results to a category for offline use.",
                            style = type.bodySmall,
                        )
                    } else
                        Text(
                            if (mode == 2)
                                "Download the organization names and email addresses permitted by your administrator."
                            else "Download contacts from your address book for review.",
                            style = type.bodyMedium,
                        )
                    if (graph) {
                        Text(
                            "Requires an Entra public client ID with " +
                                if (mode == 1) "Contacts.Read." else "User.ReadBasic.All.",
                            style = type.bodyMedium,
                        )
                        Field("Application (client) ID", clientId) { clientId = it }
                        TextButton({ ctx.open("$PROJECT/blob/main/docs/ARCHITECTURE.md") }) {
                            Text("Registration guide")
                        }
                    } else if (stored != null || unavailable) {
                        Panel {
                            Text(
                                if (unavailable) "Saved account unavailable"
                                else "Saved company account",
                                style = type.titleMedium,
                            )
                            stored?.let {
                                Text(it.login.ifBlank { it.email })
                                Text(it.endpoint, style = type.bodySmall)
                            }
                            TextButton(::forget) { Text("Forget account") }
                        }
                    } else {
                        Field(
                            if (dav) "HTTPS collection URL" else "Server or webmail URL",
                            server,
                            KeyboardType.Uri,
                        ) {
                            server = it.trim()
                            secret = ""
                        }
                        Text(
                            if (endpoint != null) "Connect to $endpoint"
                            else
                                "Check your organization’s HTTPS address before entering credentials.",
                            color = colors.primary,
                            style = type.bodySmall,
                        )
                        if (active)
                            Field("Work email", email, KeyboardType.Email) { email = it.trim() }
                        Field(
                            if (active) "Username (defaults to email)" else "Email or DOMAIN\\user",
                            login,
                        ) {
                            login = it
                        }
                        Secret(if (dav) "App password" else "Password", secret) { secret = it }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(rememberLogin, { rememberLogin = it })
                            Text("Remember this account on this device")
                        }
                        Text(
                            "After a successful connection, the optional saved login is encrypted for this server. Anyone using the unlocked app can use it. Use only if your organization permits it.",
                            style = type.bodySmall,
                            color = colors.onSurfaceVariant,
                        )
                    }
                    Button(::connect, Modifier.fillMaxWidth(), enabled = ready) {
                        Text(if (search) "Search directory" else "Download contacts")
                    }
                    if (status.isNotBlank())
                        Panel {
                            Text(status, color = colors.onSurface)
                            LogActions()
                        }
                }
        }
    }
}

@Composable
internal fun Results(
    vm: Book,
    rows: List<SpareContact>,
    saved: List<SpareContact>,
    category: String,
    change: (String) -> Unit,
    search: Boolean,
    back: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf(false) }
    var onlyEmails by remember { mutableStateOf(false) }
    val group = category.trim()
    val existing = remember(saved, group) { saved.filter { it.category.equals(group, true) } }
    val keys = remember(existing) { existing.mapTo(hashSetOf()) { it.saveKey() } }
    val shown =
        remember(rows, query, onlyEmails) {
            rows.filter { it.matchesSearch(query) && (!onlyEmails || it.email.isNotBlank()) }
        }
    val fresh = remember(shown, keys) { shown.filterNot { it.saveKey() in keys } }
    val valid = group.length in 1..256
    fun save(items: List<SpareContact>) {
        vm.saveDirectory(
            if (onlyEmails) items.map { SpareContact(name = it.name, email = it.email) } else items,
            existing.firstOrNull()?.category ?: group,
        )
    }
    if (rows.isEmpty()) {
        Empty(
            "No contacts found",
            if (search) "Try a different name or email."
            else "This address book returned no contacts. For coworkers, use Directory search.",
            Icons.Rounded.Search,
            "Back",
            back,
        )
        return
    }
    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Text("${rows.size} contacts", style = type.headlineSmall)
            if (search && rows.size == 100) Text("Narrow your search for more precise results.")
            Field("Company category", category) { change(it) }
            val categories = remember(saved) { saved.map { it.category }.distinct().sorted() }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(categories) { value ->
                    FilterChip(value == group, { change(value) }, { Text(value) })
                }
            }
            Field("Filter results", query) { query = it }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(onlyEmails, { onlyEmails = it })
                Text("Names and email addresses only")
            }
            Button(
                { confirm = true },
                Modifier.fillMaxWidth(),
                enabled = valid && fresh.isNotEmpty() && !vm.busy,
            ) {
                Text("Save ${fresh.size} new contacts")
            }
            if (existing.isNotEmpty())
                TextButton({ vm.openCategory(existing.first().category) }) {
                    Text("Open $group · ${existing.size} saved")
                }
        }
        items(shown, key = { it.saveKey() }) { p ->
            Panel {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Avatar(p, 40.dp)
                    Column(Modifier.weight(1f)) {
                        Text(p.name, style = type.titleMedium)
                        if (!onlyEmails && p.job.isNotBlank()) Text(p.job, style = type.bodyMedium)
                    }
                    if (p.saveKey() in keys)
                        Icon(Icons.Rounded.CheckCircle, "Saved", tint = colors.primary)
                    else
                        TextButton({ save(listOf(p)) }, enabled = valid && !vm.busy) {
                            Text("Save")
                        }
                }
                if (p.email.isNotBlank())
                    SelectionContainer { Text(p.email, color = colors.onSurfaceVariant) }
                if (!onlyEmails) DialNumbers(p)
            }
        }
    }
    if (confirm)
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Save to $group?") },
            text = {
                Text(
                    "Add ${fresh.size} contacts to Company for offline access. Existing contacts stay unchanged."
                )
            },
            confirmButton = {
                TextButton({
                    confirm = false
                    save(fresh)
                }) {
                    Text("Save contacts")
                }
            },
            dismissButton = { TextButton({ confirm = false }) { Text("Cancel") } },
        )
}

@Composable
internal fun DialNumbers(person: SpareContact) {
    val ctx = LocalContext.current
    for (number in person.numbers) {
        FilledTonalButton({ ctx.dial(number) }) {
            Icon(Icons.Rounded.Call, null)
            Spacer(Modifier.width(8.dp))
            Text("Call $number")
        }
    }
}
