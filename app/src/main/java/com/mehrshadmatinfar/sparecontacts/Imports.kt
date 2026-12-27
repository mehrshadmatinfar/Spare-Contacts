package com.mehrshadmatinfar.sparecontacts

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
    var provider by remember { mutableStateOf("") }
    var locked by remember { mutableStateOf<ByteArray?>(null) }
    var pass by remember { mutableStateOf("") }
    val open =
        rememberLauncherForActivityResult(OpenDocument()) { uri: Uri? ->
            if (uri != null)
                vm.runTask(
                    "Check that this is a valid VCF, CSV or Spare Contact backup up to 16 MiB."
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
        provider = ""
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
                    "View live contacts and birthdays in the Phone tab",
                ) {
                    vm.importing = false
                    vm.page = Page.Phone
                }
                Option(
                    Icons.Rounded.FolderOpen,
                    "Open file",
                    "vCard, CSV, JSON or encrypted .spare backup",
                ) {
                    file()
                }
            }
            Panel {
                Option(
                    Icons.Rounded.ManageAccounts,
                    "Accounts",
                    "Connect or manage an address book in Settings",
                ) {
                    vm.importing = false
                    vm.manageAccounts()
                }
                Option(
                    Icons.Rounded.Email,
                    "Google Contacts",
                    "Import a Google CSV or vCard export",
                ) {
                    provider = "Google"
                }
            }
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
                            val contents =
                                withContext(Dispatchers.Default) { Transfer.restore(bytes, secret) }
                            locked = null
                            vm.restoreProfiles = contents.profiles
                            vm.review(contents.contacts)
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
}
