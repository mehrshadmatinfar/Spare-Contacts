package com.mehrshadmatinfar.sparecontacts

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import com.mehrshadmatinfar.sparecontacts.data.SpareContact
import kotlinx.coroutines.*

const val PROJECT = "https://github.com/mehrshadmatinfar/Spare-Contacts"

@Composable
fun Secret(label: String, password: String, change: (String) -> Unit) {
    OutlinedTextField(
        password,
        change,
        Modifier.fillMaxWidth(),
        singleLine = true,
        label = { Text(label) },
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
    )
}

@Composable
fun Settings(vm: Book, people: List<SpareContact>) {
    val ctx = LocalContext.current
    val permission =
        rememberLauncherForActivityResult(RequestPermission()) { allowed ->
            vm.update(reminders = allowed)
            if (!allowed)
                vm.error = "Enable notifications in Android settings to get birthday reminders."
        }
    var logs by remember { mutableStateOf(false) }
    var includeProfiles by remember { mutableStateOf(true) }
    var includePasswords by remember { mutableStateOf(false) }
    var backup by remember { mutableStateOf(false) }
    var password by remember { mutableStateOf("") }
    var encrypted by remember { mutableStateOf(true) }
    val save =
        rememberLauncherForActivityResult(CreateDocument("application/octet-stream")) { uri ->
            if (uri != null) {
                val secret = password
                val protect = encrypted
                val profiles = if (protect && includeProfiles) vm.accounts.items else emptyList()
                val secrets = profiles.isNotEmpty() && includePasswords
                if (protect && secret.isEmpty())
                    vm.error = "The password was cleared. Please start the backup again."
                else
                    vm.runTask(
                        "Couldn’t create a backup. Check storage and the 16 MiB file limit."
                    ) {
                        withContext(Dispatchers.IO) {
                            val bytes =
                                Transfer.backup(
                                    people,
                                    if (protect) secret else "",
                                    profiles,
                                    secrets,
                                )
                            requireNotNull(ctx.contentResolver.openOutputStream(uri, "wt")).use {
                                it.write(bytes)
                            }
                        }
                        ctx.toast("Backup saved")
                    }
            }
            password = ""
        }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 22.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Panel {
            Option(
                Icons.Rounded.ManageAccounts,
                "Accounts",
                if (vm.accounts.items.isEmpty()) "Add a work or personal account"
                else "${vm.accounts.items.size} saved · Manage sign-in and icons",
            ) {
                vm.manageAccounts()
            }
        }
        Section("Appearance")
        Choices(Mode.entries.map { it.name }, vm.mode.ordinal) {
            vm.update(mode = Mode.entries[it])
        }
        Section("Birthdays")
        Panel {
            Choices(CalendarType.entries.map { it.label }, vm.calendar.ordinal) {
                vm.update(type = CalendarType.entries[it])
            }
            Text(
                "Used for new birthdays and reminders. Widget calendars are independent.",
                style = type.bodySmall,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Birthday reminders", style = type.titleMedium)
                    Text("Once per person after 8 AM local time", style = type.bodySmall)
                }
                Switch(
                    vm.alerts,
                    { on ->
                        if (on && Build.VERSION.SDK_INT >= 33)
                            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                        else vm.update(reminders = on)
                    },
                )
            }
            HorizontalDivider()
            Text("Home screen widgets", style = type.titleMedium)
            var portraits by remember {
                mutableStateOf(ctx.settings.getBoolean("portraitWidget", false))
            }
            var smile by remember { mutableStateOf(ctx.settings.getBoolean("widgetFaces", true)) }
            Text("4 × 1 layout", style = type.labelMedium)
            Choices(listOf("List", "Portraits"), if (portraits) 1 else 0) {
                portraits = it == 1
                ctx.settings.edit { putBoolean("portraitWidget", portraits) }
                ctx.refresh()
            }
            Text("When a photo is missing", style = type.labelMedium)
            Choices(listOf("Faces", "Initials"), if (smile) 0 else 1) {
                smile = it == 0
                ctx.settings.edit { putBoolean("widgetFaces", smile) }
                ctx.refresh()
            }
            Text(
                "Long-press your home screen and open Widgets. Choose Spare Contact, then Jalali or Gregorian. Choose 1 × 1, 2 × 1 or 4 × 1. Today’s birthdays stand out. Photos and names are visible on your home screen.",
                style = type.bodySmall,
            )
        }
        Section("Your data")
        Panel {
            Option(
                Icons.Rounded.PersonAddAlt1,
                "Import or restore",
                "Phone, vCard, CSV or encrypted backup",
            ) {
                vm.importing = true
            }
            Option(
                Icons.Rounded.Save,
                "Back up data",
                "${people.size} contacts · ${vm.accounts.items.size} accounts",
            ) {
                if (vm.accounts.loading) vm.error = "Accounts are loading. Try again shortly."
                else if (people.isEmpty() && vm.accounts.items.isEmpty())
                    vm.error = "Add a contact or an account before making a backup."
                else {
                    encrypted = true
                    includeProfiles = true
                    includePasswords = false
                    password = ""
                    backup = true
                }
            }
            Option(
                Icons.AutoMirrored.Rounded.ReceiptLong,
                "Connection log",
                "View, share or clear recent results",
            ) {
                logs = true
            }
        }
        Section("About")
        Panel {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Image(
                    androidx.compose.ui.res.painterResource(R.drawable.spare_logo),
                    null,
                    Modifier.size(52.dp),
                )
                Column {
                    Text("Spare Contact", style = type.titleMedium)
                    Text("Mehrshad Matinfar")
                }
            }
            Text(
                "Your contacts stay in this app. Calls, messages, sharing and profile links send the selected details to the app you open.",
                style = type.bodySmall,
            )
            Option(Icons.Rounded.BugReport, "Report a bug", "GitHub Issues") {
                ctx.open("$PROJECT/issues")
            }
            Option(Icons.AutoMirrored.Rounded.Send, "Telegram", "@mehrshadmatinfar") {
                ctx.open("https://t.me/mehrshadmatinfar")
            }
            Option(Icons.Rounded.Code, "View source", "MIT license") { ctx.open(PROJECT) }
        }
    }
    if (backup) {
        var again by remember { mutableStateOf("") }
        fun cancel() {
            password = ""
            backup = false
        }
        AlertDialog(
            onDismissRequest = { cancel() },
            title = { Text("Back up data") },
            text = {
                Column(
                    Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            encrypted,
                            {
                                encrypted = it
                                includePasswords = false
                            },
                            enabled = people.isNotEmpty(),
                        )
                        Text("Encrypt backup")
                    }
                    if (encrypted) {
                        if (vm.accounts.items.isNotEmpty()) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(
                                    includeProfiles,
                                    {
                                        includeProfiles = it
                                        includePasswords = false
                                    },
                                    enabled = people.isNotEmpty(),
                                )
                                Text("Accounts and icons (${vm.accounts.items.size})")
                            }
                            if (
                                includeProfiles &&
                                    vm.accounts.items.any { it.password.isNotEmpty() }
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(includePasswords, { includePasswords = it })
                                    Text("Include saved account passwords")
                                }
                                Text(
                                    if (includePasswords)
                                        "Anyone with the backup password can use these logins. Only include them if your organization permits it."
                                    else
                                        "Sign in again after restoring. Session tokens are always excluded.",
                                    style = type.bodySmall,
                                )
                            }
                        }
                        Secret("Password · 8+ characters", password) { password = it }
                        Secret("Confirm password", again) { again = it }
                        Text(
                            "Keep the password safe. It cannot be recovered.",
                            style = type.bodySmall,
                        )
                    } else
                        Text(
                            "Anyone with the JSON file can read your contacts, photos and notes. Accounts are excluded.",
                            color = colors.error,
                        )
                }
            },
            confirmButton = {
                TextButton(
                    {
                        backup = false
                        save.launch(
                            "SpareContact-${vm.today}." + if (encrypted) "spare" else "json"
                        )
                    },
                    enabled = !encrypted || (password.length >= 8 && password == again),
                ) {
                    Text("Choose location")
                }
            },
            dismissButton = { TextButton({ cancel() }) { Text("Cancel") } },
        )
    }
    if (logs) {
        val log = ctx.settings.getString("log", "").orEmpty()
        AlertDialog(
            onDismissRequest = { logs = false },
            title = { Text("Connection log") },
            text = {
                Text(
                    log.ifBlank { "No entries yet." },
                    Modifier.verticalScroll(rememberScrollState()),
                    style = type.bodySmall,
                )
            },
            confirmButton = { TextButton({ logs = false }) { Text("Close") } },
            dismissButton = {
                Row {
                    TextButton(
                        {
                            ctx.settings.edit().remove("log").apply()
                            logs = false
                        },
                        enabled = log.isNotEmpty(),
                    ) {
                        Text("Clear")
                    }
                    TextButton({ ctx.copyLog() }, enabled = log.isNotEmpty()) { Text("Copy") }
                    TextButton({ ctx.shareText(log) }, enabled = log.isNotEmpty()) { Text("Share") }
                }
            },
        )
    }
}

@Composable
fun Preview(vm: Book, list: List<SpareContact>, existing: List<SpareContact>) {
    val profiles =
        vm.restoreProfiles
            .filter { p -> vm.accounts.items.none { it.identity == p.identity } }
            .distinctBy { it.identity }
    var restoreAccounts by remember(vm.restoreProfiles) { mutableStateOf(true) }
    val withProfiles = restoreAccounts && profiles.isNotEmpty()
    val suggested =
        remember(list, existing) {
            val seen = existing.map { it.identity() }.toMutableSet()
            list.indices.filter { seen.add(list[it].identity()) }.toSet()
        }
    var selected by remember(list, suggested) { mutableStateOf(suggested) }
    var emails by remember { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    val filtered =
        remember(list, query, emails) {
            list.indices.filter { i ->
                val p = list[i]
                (!emails || p.email.isNotBlank()) && p.matchesSearch(query)
            }
        }
    Scaffold(
        topBar = { Bar("Review import", vm::back) },
        bottomBar = {
            Button(
                {
                    vm.insert(
                        selected.sorted().map { i ->
                            list[i].let { p ->
                                if (emails)
                                    SpareContact(
                                        name = p.name,
                                        email = p.email,
                                        company = p.company,
                                        category = p.category,
                                    )
                                else p
                            }
                        },
                        withProfiles,
                    )
                },
                Modifier.navigationBarsPadding().fillMaxWidth().padding(16.dp),
                enabled = !vm.accounts.loading && (selected.isNotEmpty() || withProfiles),
            ) {
                Text(
                    if (withProfiles)
                        if (selected.isEmpty())
                            "Restore ${profiles.size} " +
                                if (profiles.size == 1) "account" else "accounts"
                        else
                            "Restore ${selected.size} contacts · ${profiles.size} " +
                                if (profiles.size == 1) "account" else "accounts"
                    else "Import ${selected.size} contacts"
                )
            }
        },
    ) { pad ->
        LazyColumn(Modifier.fillMaxSize().padding(pad).padding(horizontal = 16.dp)) {
            if (vm.restoreProfiles.isNotEmpty())
                item {
                    Panel {
                        if (profiles.isEmpty()) Text("These accounts are already on this device.")
                        else {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(restoreAccounts, { restoreAccounts = it })
                                Text("Restore accounts and icons", style = type.titleMedium)
                            }
                            for (a in profiles) Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                AccountImage(a.title, a.icon, a.photo)
                                Column {
                                    Text(a.title)
                                    Text(
                                        a.method.title +
                                            " · " +
                                            if (a.password.isNotEmpty()) "Includes password"
                                            else "Sign in again",
                                        style = type.bodySmall,
                                    )
                                    if (a.method != Method.Device && a.method != Method.Graph)
                                        Text(a.endpoint, style = type.bodySmall)
                                }
                            }
                            Text(
                                "Check each server before restoring. Existing accounts are skipped.",
                                style = type.bodySmall,
                            )
                        }
                    }
                }
            if (list.isNotEmpty())
                item {
                    Text(
                        "Adds private copies. Likely duplicates are unchecked. Existing records stay unchanged.",
                        style = type.bodySmall,
                    )
                    Field("Search", query) { query = it }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            emails,
                            { v ->
                                emails = v
                                selected =
                                    suggested.filter { !v || list[it].email.isNotBlank() }.toSet()
                            },
                        )
                        Text("Names and email addresses only", style = type.bodyMedium)
                    }
                    Row {
                        TextButton({ selected = selected + filtered }) { Text("Select shown") }
                        TextButton({ selected = emptySet() }) { Text("Clear all") }
                    }
                }
            items(filtered, key = { it }) { i ->
                val p = list[i]
                Row(
                    Modifier.fillMaxWidth()
                        .toggleable(i in selected) {
                            selected = if (it) selected + i else selected - i
                        }
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(i in selected, null)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(p.name, style = type.titleMedium)
                        Text(
                            if (emails) p.email
                            else
                                listOfNotNull(
                                        p.phone.replace("\n", ", "),
                                        p.email,
                                        p.job,
                                        p.birthday?.label(),
                                    )
                                    .filter(String::isNotBlank)
                                    .joinToString(" · "),
                            style = type.bodySmall,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (i !in suggested)
                            Text(
                                "Possible duplicate",
                                color = colors.primary,
                                style = type.labelSmall,
                            )
                    }
                }
            }
        }
    }
}
