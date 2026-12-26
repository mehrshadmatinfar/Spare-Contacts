package com.mehrshadmatinfar.sparecontacts

import android.Manifest
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*

@Composable
fun Imports(vm: Book) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var provider by remember { mutableStateOf("") }
    var job by remember { mutableStateOf<Job?>(null) }
    var device by remember { mutableStateOf<DeviceCode?>(null) }
    var locked by remember { mutableStateOf<ByteArray?>(null) }
    var pass by remember { mutableStateOf("") }
    var server by remember { mutableStateOf("") }
    var user by remember { mutableStateOf("") }
    var id by remember { mutableStateOf(ctx.settings.getString("clientId", "").orEmpty()) }
    val permission =
        rememberLauncherForActivityResult(RequestPermission()) { allowed ->
            if (allowed)
                vm.runTask("Couldn’t read phone contacts. Check permission in Android settings.") {
                    vm.review(withContext(Dispatchers.IO) { ctx.phoneBook() })
                }
            else vm.error = "Contact access was denied. You can still import VCF files."
        }
    val open =
        rememberLauncherForActivityResult(OpenDocument()) { uri: Uri? ->
            if (uri != null)
                vm.runTask(
                    "Check that this is a valid VCF, CSV or Spare Contacts backup up to 16 MiB."
                ) {
                    val bytes =
                        withContext(Dispatchers.IO) {
                            requireNotNull(ctx.contentResolver.openInputStream(uri)).limited()
                        }
                    if (bytes.take(7) == "SPARE01".toByteArray().toList()) locked = bytes
                    else vm.review(withContext(Dispatchers.Default) { Transfer.read(bytes) })
                }
        }
    fun file() = open.launch(arrayOf("*/*"))
    fun close() {
        job?.cancel()
        job = null
        server = ""
        user = ""
        pass = ""
        provider = ""
        device = null
    }
    Scaffold(topBar = { Bar("Import or restore", vm::back) }) { pad ->
        Column(
            Modifier.fillMaxSize()
                .padding(pad)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                "Choose which entries to copy. This app never changes the original address book.",
                style = type.bodyMedium,
            )
            Panel {
                Option(
                    Icons.Rounded.PhoneAndroid,
                    "Phone contacts",
                    "Read numbers, birthdays and email addresses",
                ) {
                    permission.launch(Manifest.permission.READ_CONTACTS)
                }
                Option(
                    Icons.Rounded.FolderOpen,
                    "Open file",
                    "vCard, CSV, JSON or encrypted .spare backup",
                ) {
                    file()
                }
            }
            Section("Email accounts")
            Panel {
                Option(
                    Icons.Rounded.Email,
                    "Google Contacts · Gmail",
                    "Sign in with your browser and export a vCard or CSV",
                ) {
                    provider = "Google"
                }
                Option(
                    Icons.Rounded.Cloud,
                    "Outlook · Exchange Online",
                    "Microsoft sign-in with a public client ID",
                ) {
                    provider = "Microsoft"
                }
                Option(Icons.Rounded.Dns, "CardDAV", "Connect to an HTTPS address book") {
                    provider = "CardDAV"
                }
            }
            Text(
                "These options do not add accounts to Android. You can choose email addresses only during review. Other providers can export a vCard or CSV for file import.",
                style = type.bodySmall,
            )
            Text(
                "Connection errors appear here and in Settings → Connection log.",
                style = type.bodySmall,
            )
        }
    }
    locked?.let { bytes ->
        AlertDialog(
            onDismissRequest = {
                locked = null
                pass = ""
            },
            title = { Text("Unlock backup") },
            text = { Secret("Password", pass) { pass = it } },
            confirmButton = {
                TextButton(
                    {
                        val secret = pass
                        pass = ""
                        vm.runTask("Incorrect password or damaged backup.") {
                            val list =
                                withContext(Dispatchers.Default) { Transfer.read(bytes, secret) }
                            locked = null
                            vm.review(list)
                        }
                    },
                    enabled = pass.isNotEmpty() && !vm.busy,
                ) {
                    Text("Unlock")
                }
            },
            dismissButton = {
                TextButton({
                    locked = null
                    pass = ""
                }) {
                    Text("Cancel")
                }
            },
        )
    }
    if (provider == "Google")
        AlertDialog(
            onDismissRequest = { close() },
            title = { Text("Google Contacts") },
            text = {
                Text(
                    "Sign in to Google Contacts in your browser. Select contacts, choose Export and save as vCard or Google CSV. Return here to open the file. If Export is hidden, use your browser’s desktop view."
                )
            },
            confirmButton = {
                TextButton({ ctx.open("https://contacts.google.com/") }) { Text("Open Google") }
            },
            dismissButton = {
                TextButton({
                    close()
                    file()
                }) {
                    Text("Open file")
                }
            },
        )
    else if (provider.isNotBlank()) {
        val ms = provider == "Microsoft"
        val code = device
        AlertDialog(
            onDismissRequest = { close() },
            title = { Text(provider) },
            text = {
                Column(
                    Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (job != null) {
                        LinearProgressIndicator()
                        if (code != null) {
                            Text(
                                "Use this code on Microsoft’s sign-in page. Approve read-only contact access, then return here."
                            )
                            Text(code.code, style = type.headlineMedium)
                            Button({ ctx.open(code.url) }) { Text("Sign in with Microsoft") }
                        } else Text("Connecting…")
                    } else if (ms) {
                        Text(
                            "Enter an Entra public client ID registered for Contacts.Read. The ID is saved on this device. Tokens are used once."
                        )
                        Field("Application (client) ID", id) { id = it.trim() }
                        TextButton({ ctx.open("$PROJECT/blob/main/docs/ARCHITECTURE.md") }) {
                            Text("Registration guide")
                        }
                    } else {
                        Text(
                            "Use the exact address book URL and an app-specific password from your provider. Credentials are sent only to that server and are not saved."
                        )
                        Field("HTTPS collection URL", server) { server = it }
                        Field("Username", user) { user = it }
                        Secret("App password", pass) { pass = it }
                    }
                }
            },
            confirmButton = {
                if (job == null)
                    TextButton(
                        {
                            val source = provider
                            val secret = pass
                            pass = ""
                            if (ms) ctx.settings.edit().putString("clientId", id).apply()
                            job =
                                scope.launch {
                                    try {
                                        val list =
                                            withContext(Dispatchers.IO) {
                                                if (ms)
                                                    Providers.microsoft(id) {
                                                        withContext(Dispatchers.Main) {
                                                            device = it
                                                        }
                                                    }
                                                else Providers.cardDav(server, user, secret)
                                            }
                                        ctx.record(source, "Connected")
                                        vm.review(list)
                                        provider = ""
                                    } catch (e: CancellationException) {
                                        throw e
                                    } catch (e: Exception) {
                                        val message = diagnostic(e)
                                        ctx.record(source, message)
                                        vm.error = message
                                    } finally {
                                        job = null
                                        device = null
                                    }
                                }
                        },
                        enabled =
                            if (ms) id.isNotBlank()
                            else server.isNotBlank() && user.isNotBlank() && pass.isNotBlank(),
                    ) {
                        Text("Connect")
                    }
            },
            dismissButton = { TextButton({ close() }) { Text("Cancel") } },
        )
    }
}
