package com.mehrshadmatinfar.sparecontacts

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.room.Room
import com.mehrshadmatinfar.sparecontacts.data.ContactsDatabase
import com.mehrshadmatinfar.sparecontacts.data.SpareContact
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { SpareContactsApp() }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpareContactsApp() {
    val context = LocalContext.current
    val dao = remember { ContactsDatabase.get(context).contacts() }
    val contacts by dao.observeAll().collectAsStateWithLifecycle(emptyList())
    val scope = rememberCoroutineScope()
    var search by remember { mutableStateOf("") }
    var showAdd by remember { mutableStateOf(false) }

    MaterialTheme(colorScheme = lightColorScheme(primary = androidx.compose.ui.graphics.Color(0xFF2479EB))) {
        Scaffold(
            topBar = { TopAppBar(title = { Text("Spare Contacts") }) },
            floatingActionButton = {
                FloatingActionButton(onClick = { showAdd = true }) {
                    Icon(Icons.Default.Add, contentDescription = "Add contact")
                }
            }
        ) { padding ->
            Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp)) {
                OutlinedTextField(
                    value = search, onValueChange = { search = it },
                    label = { Text("Search contacts") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(12.dp))
                val visible = contacts.filter {
                    it.name.contains(search, ignoreCase = true) ||
                        it.phone.contains(search) ||
                        it.category.contains(search, ignoreCase = true)
                }
                if (visible.isEmpty()) {
                    Text("No contacts yet. Tap + to add one.", modifier = Modifier.padding(16.dp))
                }
                LazyColumn {
                    items(visible, key = { it.id }) { contact ->
                        ListItem(
                            headlineContent = { Text(contact.name) },
                            supportingContent = { Text("${contact.category} · ${contact.phone}") },
                            trailingContent = {
                                Row {
                                    IconButton(onClick = { launchUrl(context, "tel:${Uri.encode(contact.phone)}") }) {
                                        Icon(Icons.Default.Call, contentDescription = "Call")
                                    }
                                    IconButton(onClick = { launchUrl(context, "smsto:${Uri.encode(contact.phone)}") }) {
                                        Icon(Icons.Default.Send, contentDescription = "SMS")
                                    }
                                }
                            }
                        )
                        HorizontalDivider()
                    }
                }
            }
        }
        if (showAdd) {
            var name by remember { mutableStateOf("") }
            var phone by remember { mutableStateOf("") }
            var category by remember { mutableStateOf("Other") }
            AlertDialog(
                onDismissRequest = { showAdd = false },
                title = { Text("New spare contact") },
                text = {
                    Column {
                        OutlinedTextField(name, { name = it }, label = { Text("Name") })
                        OutlinedTextField(phone, { phone = it }, label = { Text("Phone") })
                        OutlinedTextField(category, { category = it }, label = { Text("Category") })
                    }
                },
                confirmButton = {
                    TextButton(
                        enabled = name.isNotBlank(),
                        onClick = {
                            scope.launch { dao.upsert(SpareContact(name = name.trim(), phone = phone.trim(), category = category.trim())) }
                            showAdd = false
                        }
                    ) { Text("Save") }
                },
                dismissButton = { TextButton(onClick = { showAdd = false }) { Text("Cancel") } }
            )
        }
    }
}

private fun launchUrl(context: android.content.Context, uri: String) {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(uri))
    try { context.startActivity(intent) }
    catch (_: android.content.ActivityNotFoundException) {
        android.widget.Toast.makeText(context, "No compatible application installed", android.widget.Toast.LENGTH_SHORT).show()
    }
}
