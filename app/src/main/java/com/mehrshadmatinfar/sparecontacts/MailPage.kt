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
        ?.setPrimaryClip(ClipData.newPlainText("Spare Contact", log))
    toast("Connection log copied")
}

internal enum class Method(val title: String, val detail: String) {
    Active("ActiveSync", "Mobile Exchange · Directory or personal contacts"),
    Ews("Exchange Web Services", "Work server · Directory or personal contacts"),
    Graph("Microsoft Graph", "Microsoft 365 · Sign in with Microsoft"),
    Dav("CardDAV", "HTTPS address book collection"),
    Device("Android account directory", "Link a directory already on this phone"),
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
    val book = vm.accounts
    val active = book.items.firstOrNull { it.id == vm.directoryId && book.connected(it) }
    if (active != null) {
        key(active.id) {
            val exit: () -> Unit = { vm.companyDirectory(false) }
            if (active.method == Method.Device) AccountDirectory(vm, saved, active, null, exit)
            else ConnectDirectory(vm, active.method, saved, active, false, exit)
        }
        return
    }
    val ready = book.items.filter { book.connected(it) }
    val last = ctx.settings.getString("lastCategory", "Work") ?: "Work"
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Directory", style = type.headlineLarge)
        if (book.loading) LinearProgressIndicator()
        else if (ready.isEmpty())
            Panel {
                Text("No connected accounts", style = type.titleMedium)
                Text(
                    "Connect an account in Settings to find people by name or email.",
                    style = type.bodyMedium,
                )
                FilledTonalButton({ vm.manageAccounts() }) { Text("Open Accounts") }
            }
        else {
            Section("Connected accounts")
            Panel {
                ready.forEachIndexed { i, a ->
                    if (i != 0) HorizontalDivider()
                    AccountRow(
                        a,
                        a.method.title +
                            if (a.email.isNotBlank() && a.email != a.title) " · ${a.email}" else "",
                    ) {
                        vm.openDirectory(a.id)
                    }
                }
            }
        }
        if (ready.isNotEmpty() && ready.size < book.items.size)
            TextButton({ vm.manageAccounts() }) { Text("Review accounts that need sign-in") }
        Section("Saved on this device")
        Panel {
            Option(
                Icons.Rounded.Business,
                "Company contacts",
                "${saved.size} saved · Browse offline",
            ) {
                vm.companyDirectory(true)
            }
            val count = saved.count { it.category.equals(last, true) }
            if (count > 0) {
                HorizontalDivider()
                Option(Icons.Rounded.Folder, "$last · $count saved", "Last company category") {
                    vm.openCategory(saved.first { it.category.equals(last, true) }.category)
                }
            }
        }
    }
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
internal fun ConnectDirectory(
    vm: Book,
    method: Method,
    saved: List<SpareContact>,
    account: CompanyAccount?,
    setup: Boolean,
    exit: () -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val graph = method == Method.Graph
    val active = method == Method.Active
    val dav = method == Method.Dav
    var mode by remember { mutableIntStateOf(account?.mode ?: if (dav) 1 else 0) }
    val search = mode == 0
    val versions = listOf("14.1", "12.1", "16.1")
    var version by remember {
        mutableIntStateOf(versions.indexOf(account?.protocol).coerceAtLeast(0))
    }
    val protocol = versions[version]
    var term by remember { mutableStateOf("") }
    var email by remember { mutableStateOf(account?.email.orEmpty()) }
    var login by remember { mutableStateOf(account?.login.orEmpty()) }
    var server by remember { mutableStateOf(if (graph) "" else account?.endpoint.orEmpty()) }
    var secret by remember { mutableStateOf("") }
    var clientId by remember {
        mutableStateOf(
            if (graph) account?.endpoint ?: ctx.settings.getString("clientId", "").orEmpty() else ""
        )
    }
    var labelName by remember { mutableStateOf(account?.name.orEmpty()) }
    var icon by remember { mutableIntStateOf(account?.icon ?: 0) }
    var photo by remember { mutableStateOf(account?.photo) }
    var job by remember { mutableStateOf<Job?>(null) }
    var deviceCode by remember { mutableStateOf<DeviceCode?>(null) }
    var status by remember { mutableStateOf("") }
    var results by remember { mutableStateOf(if (setup) null else vm.directoryResults) }
    var category by remember {
        mutableStateOf(ctx.settings.getString("lastCategory", "Work") ?: "Work")
    }
    val endpoint =
        remember(server) {
            runCatching {
                    when (method) {
                        Method.Graph,
                        Method.Device -> null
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
        else if (results != null) {
            results = null
            vm.directoryResults = null
        } else {
            secret = ""
            exit()
        }
    }
    BackHandler { back() }
    fun connect() {
        if (job != null) return
        val savedAccount = account.takeUnless { setup }
        if (
            !setup &&
                (savedAccount == null || (!graph && savedAccount.endpoint != endpoint?.toString()))
        )
            return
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
        val name =
            if (setup && search && term.isBlank()) {
                if (active) address
                else if (graph) "" else username.substringAfterLast('\\').substringBefore('@')
            } else term.trim()
        val appId = clientId.trim()
        val started = android.os.SystemClock.elapsedRealtime()
        fun record(message: String) {
            val elapsed = android.os.SystemClock.elapsedRealtime() - started
            ctx.record(label, "$message · $elapsed ms")
        }
        var graphSession: String? = null
        val profile =
            if (setup)
                CompanyAccount(
                    if (graph) appId else requireNotNull(endpoint).toString(),
                    address,
                    login.trim(),
                    password,
                    protocol,
                    method,
                    account?.id ?: UUID.randomUUID().toString(),
                    labelName.trim(),
                    icon,
                    photo,
                    mode,
                )
            else null
        if (
            profile != null &&
                vm.accounts.items.any { it.id != profile.id && it.identity == profile.identity }
        ) {
            status = "This account is already saved. Select it in Accounts to sign in again."
            return
        }
        status = ""
        job =
            scope.launch {
                try {
                    val list =
                        withContext(Dispatchers.IO) {
                            when (method) {
                                Method.Device -> error("Use Android directory")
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
                                        if (setup)
                                            Providers.token(appId, permission) {
                                                withContext(Dispatchers.Main) { deviceCode = it }
                                            }
                                        else
                                            requireNotNull(
                                                vm.accounts.sessions[requireNotNull(account).id]
                                            )
                                    graphSession = token
                                    if (setup && search && name.isBlank()) emptyList()
                                    else Providers.graph(token, mode != 1, if (search) name else "")
                                }
                                Method.Dav ->
                                    Providers.cardDav(
                                        requireNotNull(endpoint).toString(),
                                        username,
                                        password,
                                    )
                            }.distinctBy { it.saveKey() }
                        }
                    status = "Received ${list.size} contacts"
                    if (profile != null) {
                        try {
                            vm.accounts.save(profile, graphSession, signedIn = true)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            status =
                                "Connected, but secure storage was unavailable. The account was not saved."
                            record(status)
                            return@launch
                        }
                        val showRows = !search || term.isNotBlank()
                        if (!showRows) status = "Account connected"
                        record(status)
                        ctx.toast("Account added to Directory")
                        vm.openDirectory(profile.id, if (showRows) list else null)
                    } else {
                        results = list
                        vm.directoryResults = list
                        record(status)
                    }
                } catch (e: CancellationException) {
                    record("Cancelled")
                    throw e
                } catch (e: Exception) {
                    status = diagnostic(e)
                    record(status)
                    if (!setup && status.startsWith("HTTP 401")) {
                        account?.let { vm.accounts.requireSignIn(it.id) }
                        vm.companyDirectory(false)
                        vm.error =
                            "Sign-in required. Open Settings → Accounts and check your login."
                    }
                } finally {
                    deviceCode = null
                    job = null
                }
            }
    }
    val ready =
        (!search || (setup && term.isBlank()) || term.trim().length in 2..256) &&
            if (graph) clientId.isNotBlank() && labelName.isNotBlank()
            else
                endpoint != null &&
                    (!setup || secret.isNotBlank()) &&
                    (email.isNotBlank() || login.isNotBlank()) &&
                    (!active || '@' in email)
    Column(Modifier.fillMaxSize().imePadding()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextButton(::back) { Text(if (job != null) "Cancel" else "Back") }
            Text(
                if (setup) method.title else account?.title.orEmpty(),
                style = type.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (setup) IconButton({ ctx.copyLog() }) { Icon(Icons.Rounded.ContentCopy, "Copy log") }
        }
        val rows = results
        when {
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
                    if (setup) {
                        ProfileFields(vm, labelName, icon, photo) { n, i, p ->
                            labelName = n
                            icon = i
                            photo = p
                        }
                        HorizontalDivider()
                        Text("Connection", style = type.titleMedium)
                    }
                    if (!dav && (!graph || setup))
                        Choices(
                            if (graph) listOf("Search", "Personal", "Organization")
                            else listOf("Directory", "Personal contacts"),
                            mode,
                        ) {
                            mode = it
                            status = ""
                        }
                    if (active && setup) {
                        Text("Protocol version", style = type.labelMedium)
                        Choices(versions, version) {
                            version = it
                            status = ""
                        }
                    }
                    if (search && setup) {
                        Text(
                            if (graph) "Sign in to enable directory search."
                            else "Sign-in checks directory access using your email or username.",
                            style = type.bodySmall,
                        )
                    } else if (search) {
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
                    if (setup && graph) {
                        Text(
                            "Enter an account name and an Entra public client ID with " +
                                if (mode == 1) "Contacts.Read." else "User.ReadBasic.All.",
                            style = type.bodyMedium,
                        )
                        Field("Application (client) ID", clientId) { clientId = it }
                        TextButton({ ctx.open("$PROJECT/blob/main/docs/ARCHITECTURE.md") }) {
                            Text("Registration guide")
                        }
                    } else if (setup) {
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
                        Text(
                            "Signing in saves this login encrypted on this device. Anyone who can open the app can use it.",
                            style = type.bodySmall,
                            color = colors.onSurfaceVariant,
                        )
                    }
                    Button(::connect, Modifier.fillMaxWidth(), enabled = ready) {
                        Text(
                            if (setup) "Sign in"
                            else if (search) "Search directory" else "Download contacts"
                        )
                    }
                    if (status.isNotBlank())
                        Panel {
                            Text(status, color = colors.onSurface)
                            if (setup) LogActions()
                            else
                                Text("For sign-in and logs, open Settings.", style = type.bodySmall)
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
