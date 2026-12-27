package com.mehrshadmatinfar.sparecontacts

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mehrshadmatinfar.sparecontacts.data.SpareContact
import kotlinx.coroutines.*

private val icons =
    listOf(
        Icons.Rounded.Business,
        Icons.Rounded.Person,
        Icons.Rounded.School,
        Icons.Rounded.Home,
        Icons.Rounded.Star,
        Icons.Rounded.Email,
    )
private val iconNames = listOf("Business", "Person", "School", "Home", "Star", "Email")

@Composable
internal fun AccountImage(name: String, icon: Int, photo: String?) {
    if (photo != null) Avatar(SpareContact(name = name, photo = photo), 48.dp)
    else
        Surface(shape = CircleShape, color = colors.primaryContainer) {
            Icon(
                icons[icon],
                null,
                Modifier.size(48.dp).padding(12.dp),
                tint = colors.onPrimaryContainer,
            )
        }
}

@Composable
internal fun ProfileFields(
    vm: Book,
    name: String,
    icon: Int,
    photo: String?,
    change: (String, Int, String?) -> Unit,
) {
    val ctx = LocalContext.current
    val picker =
        rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
            if (uri != null)
                vm.runTask("Choose a smaller image in JPEG, WebP or PNG format.") {
                    val value = withContext(Dispatchers.IO) { ctx.photo(uri) }
                    change(name, icon, value)
                }
        }
    Field("Account name", name) { change(it.take(100), icon, photo) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        AccountImage(name, icon, photo)
        TextButton({ picker.launch("image/*") }) {
            Icon(Icons.Rounded.AddPhotoAlternate, null)
            Spacer(Modifier.width(6.dp))
            Text("Choose photo")
        }
    }
    Row(Modifier.horizontalScroll(rememberScrollState())) {
        icons.forEachIndexed { i, image ->
            IconToggleButton(
                checked = photo == null && icon == i,
                onCheckedChange = { change(name, i, null) },
            ) {
                Icon(
                    image,
                    iconNames[i],
                    tint =
                        if (photo == null && icon == i) colors.primary else colors.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
internal fun AccountRow(a: CompanyAccount, detail: String, click: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = click).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        AccountImage(a.title, a.icon, a.photo)
        Column(Modifier.weight(1f)) {
            Text(a.title, style = type.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                detail,
                style = type.bodySmall,
                color = colors.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(Icons.Rounded.ChevronRight, null, tint = colors.onSurfaceVariant)
    }
}

@Composable
internal fun AccountSettings(vm: Book) {
    val book = vm.accounts
    var adding by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<CompanyAccount?>(null) }
    var method by remember { mutableStateOf<Method?>(null) }
    val current = selected
    val service = method
    fun back() {
        when {
            service != null -> method = null
            current != null -> selected = null
            adding -> adding = false
            else -> vm.accountsOpen = false
        }
    }
    BackHandler { if (!vm.busy) back() }
    if (service != null) {
        Surface(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 16.dp)) {
            if (service == Method.Device)
                AccountDirectory(
                    vm,
                    emptyList(),
                    null,
                    { source ->
                        val profile =
                            CompanyAccount(
                                source.id.toString(),
                                "",
                                source.label,
                                "",
                                "",
                                Method.Device,
                                id = current?.id ?: java.util.UUID.randomUUID().toString(),
                                name = current?.name.orEmpty(),
                                icon = current?.icon ?: 0,
                                photo = current?.photo,
                            )
                        vm.runTask(
                            "Could not link this account. Check whether it is already listed."
                        ) {
                            book.save(profile)
                            vm.openDirectory(profile.id)
                        }
                    },
                    ::back,
                )
            else ConnectDirectory(vm, service, emptyList(), current, true, ::back)
        }
        return
    }
    Scaffold(
        topBar = {
            Bar(
                when {
                    current != null -> "Manage account"
                    adding -> "Add account"
                    else -> "Accounts"
                },
                ::back,
            )
        }
    ) { pad ->
        Column(
            Modifier.fillMaxSize()
                .padding(pad)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when {
                current != null -> {
                    var name by remember { mutableStateOf(current.name) }
                    var icon by remember { mutableIntStateOf(current.icon) }
                    var photo by remember { mutableStateOf(current.photo) }
                    var confirm by remember { mutableStateOf(false) }
                    Panel {
                        Text(current.method.title, style = type.titleMedium)
                        if (current.method != Method.Graph)
                            Text(current.email.ifBlank { current.login })
                        if (current.method !in listOf(Method.Device, Method.Graph))
                            Text(current.endpoint, style = type.bodySmall)
                        ProfileFields(vm, name, icon, photo) { n, i, p ->
                            name = n
                            icon = i
                            photo = p
                        }
                        Button(
                            {
                                vm.runTask(
                                    "Could not update this account. Check the name or device storage."
                                ) {
                                    book.save(current.customize(name, icon, photo))
                                    selected = null
                                }
                            },
                            Modifier.fillMaxWidth(),
                            enabled = current.method != Method.Graph || name.isNotBlank(),
                        ) {
                            Text("Save changes")
                        }
                    }
                    if (book.connected(current))
                        OutlinedButton({ vm.openDirectory(current.id) }, Modifier.fillMaxWidth()) {
                            Text("Open directory")
                        }
                    TextButton({ method = current.method }) {
                        Text(
                            if (current.method == Method.Device) "Link directory again"
                            else "Sign in again"
                        )
                    }
                    TextButton({ confirm = true }) { Text("Remove account", color = colors.error) }
                    if (confirm)
                        AlertDialog(
                            onDismissRequest = { confirm = false },
                            title = { Text("Remove account?") },
                            text = {
                                Text(
                                    "The local login and icon will be removed. Company contacts you saved will stay on this device."
                                )
                            },
                            confirmButton = {
                                TextButton({
                                    confirm = false
                                    vm.runTask("Could not remove account.") {
                                        book.remove(current.id)
                                        selected = null
                                    }
                                }) {
                                    Text("Remove")
                                }
                            },
                            dismissButton = { TextButton({ confirm = false }) { Text("Cancel") } },
                        )
                }
                adding -> {
                    Text(
                        "Choose an approved service. Spare Contact won’t add an account to Android.",
                        style = type.bodyMedium,
                    )
                    Panel {
                        Method.entries.forEachIndexed { i, m ->
                            if (i != 0) HorizontalDivider()
                            Option(
                                when (m) {
                                    Method.Active -> Icons.Rounded.Sync
                                    Method.Ews -> Icons.Rounded.Business
                                    Method.Graph -> Icons.Rounded.Cloud
                                    Method.Dav -> Icons.Rounded.Dns
                                    Method.Device -> Icons.Rounded.AccountCircle
                                },
                                m.title,
                                m.detail,
                            ) {
                                method = m
                            }
                        }
                    }
                    Text(
                        "For a Google Contacts export, use Import or restore in Settings.",
                        style = type.bodySmall,
                    )
                }
                else -> {
                    if (book.loading) LinearProgressIndicator()
                    else if (book.items.isEmpty())
                        Text(
                            "Connect a work or personal address book to search it from Directory.",
                            style = type.bodyLarge,
                        )
                    else
                        Panel {
                            book.items.forEachIndexed { i, a ->
                                if (i != 0) HorizontalDivider()
                                AccountRow(
                                    a,
                                    a.method.title +
                                        " · " +
                                        if (book.connected(a)) "Available" else "Sign in required",
                                ) {
                                    selected = a
                                }
                            }
                        }
                    Button({ adding = true }, Modifier.fillMaxWidth(), enabled = !book.loading) {
                        Icon(Icons.Rounded.Add, null)
                        Spacer(Modifier.width(6.dp))
                        Text("Add account")
                    }
                    if (book.unreadable.isNotEmpty()) {
                        var confirm by remember { mutableStateOf(false) }
                        Text(
                            "A saved login could not be opened on this device.",
                            color = colors.error,
                        )
                        TextButton({ confirm = true }) { Text("Remove unreadable logins") }
                        if (confirm)
                            AlertDialog(
                                onDismissRequest = { confirm = false },
                                title = { Text("Remove unreadable logins?") },
                                text = {
                                    Text(
                                        "You will need to sign in again. Saved contacts stay on your device."
                                    )
                                },
                                confirmButton = {
                                    TextButton({
                                        confirm = false
                                        vm.runTask("Could not remove unreadable logins.") {
                                            book.unreadable.forEach { book.remove(it) }
                                        }
                                    }) {
                                        Text("Remove")
                                    }
                                },
                                dismissButton = {
                                    TextButton({ confirm = false }) { Text("Cancel") }
                                },
                            )
                    }
                    Text(
                        "Tap an account to change its icon, sign in again or remove it. Use an encrypted backup to transfer account settings.",
                        style = type.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
