package com.mehrshadmatinfar.sparecontacts

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Email
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.Directory as RemoteDirectory
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.mehrshadmatinfar.sparecontacts.data.SpareContact
import kotlinx.coroutines.*

internal data class AccountSource(val id: Long, val label: String, val export: Boolean)

internal fun Context.accountSources(): List<AccountSource> = buildList {
    contentResolver
        .query(
            RemoteDirectory.CONTENT_URI,
            arrayOf(
                android.provider.BaseColumns._ID,
                RemoteDirectory.DISPLAY_NAME,
                RemoteDirectory.ACCOUNT_NAME,
                RemoteDirectory.EXPORT_SUPPORT,
            ),
            null,
            null,
            null,
        )
        ?.use { cursor ->
            while (cursor.moveToNext()) {
                val id = cursor.getLong(0)
                if (id == RemoteDirectory.DEFAULT || id == RemoteDirectory.LOCAL_INVISIBLE) continue
                val name =
                    listOfNotNull(cursor.getString(1), cursor.getString(2))
                        .distinct()
                        .joinToString(" · ")
                        .ifBlank { "Directory $id" }
                add(
                    AccountSource(
                        id,
                        name,
                        cursor.getInt(3) == RemoteDirectory.EXPORT_SUPPORT_ANY_ACCOUNT,
                    )
                )
            }
        }
}

internal fun Context.lookup(source: AccountSource, term: String, mode: Int): List<SpareContact> {
    require(term.trim().length in 2..256)
    if (source !in accountSources())
        throw ProviderFailure("Account changed. Reopen this directory.")
    val uri =
        when (mode) {
                0 -> Email.CONTENT_FILTER_URI
                1 -> Phone.CONTENT_FILTER_URI
                else -> ContactsContract.Contacts.CONTENT_FILTER_URI
            }
            .buildUpon()
            .appendPath(term.trim())
            .appendQueryParameter(ContactsContract.DIRECTORY_PARAM_KEY, source.id.toString())
            .appendQueryParameter(ContactsContract.LIMIT_PARAM_KEY, "100")
            .build()
    val columns =
        when (mode) {
            0 -> arrayOf(Email.DISPLAY_NAME, Email.ADDRESS)
            1 -> arrayOf(Phone.DISPLAY_NAME, Phone.NUMBER)
            else -> arrayOf(ContactsContract.Contacts.DISPLAY_NAME)
        }
    return buildList {
        val cursor =
            contentResolver.query(uri, columns, null, null, null)
                ?: throw ProviderFailure("This provider did not return results. Try name lookup.")
        cursor.use {
            while (size < 100 && it.moveToNext()) {
                val value = if (mode < 2) it.getString(1).orEmpty() else ""
                val name = it.getString(0).orEmpty().ifBlank { value }
                if (name.isNotBlank())
                    add(
                        SpareContact(
                            name = name,
                            email = if (mode == 0) value else "",
                            phone = if (mode == 1) value else "",
                            category = "Work",
                        )
                    )
            }
        }
    }
}

@Composable
internal fun AccountDirectory(
    vm: Book,
    saved: List<SpareContact>,
    profile: CompanyAccount?,
    link: ((AccountSource) -> Unit)?,
    exit: () -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var granted by remember {
        mutableStateOf(
            ctx.checkSelfPermission(Manifest.permission.READ_CONTACTS) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val permission =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
            granted = it
        }
    var sources by remember { mutableStateOf<List<AccountSource>?>(null) }
    var selected by remember { mutableStateOf<AccountSource?>(null) }
    var term by remember { mutableStateOf("") }
    var mode by remember { mutableIntStateOf(0) }
    var results by remember { mutableStateOf<List<SpareContact>?>(null) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var category by remember {
        mutableStateOf(ctx.settings.getString("lastCategory", "Work") ?: "Work")
    }
    fun back() {
        if (results != null) results = null else exit()
    }
    BackHandler { back() }
    LaunchedEffect(granted) {
        if (granted)
            try {
                val found = withContext(Dispatchers.IO) { ctx.accountSources() }
                val eligible =
                    if (profile == null) found
                    else
                        found.filter {
                            it.id.toString() == profile.endpoint && it.label == profile.login
                        }
                sources = eligible
                selected = eligible.singleOrNull()
                if (eligible.isEmpty() && profile != null)
                    message = "Directory unavailable. Link it again in Settings → Accounts."
                if (found.isEmpty()) {
                    message =
                        "No work directory is exposed to this Android profile. Try an approved server connection."
                    ctx.record("Android directory", message)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                message = diagnostic(e)
                ctx.record("Android directory", message)
            }
    }

    Column(Modifier.fillMaxSize().imePadding()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(::back) { Text("Back") }
            if (link != null) LogActions()
        }
        val source = selected
        val list = results
        if (list != null && source != null) {
            if (source.export && mode != 2)
                Results(vm, list, saved, category, { category = it }, true, ::back)
            else
                Column(
                    Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("Read-only results · ${list.size}", style = type.titleLarge)
                    Text("Saving is unavailable for restricted directories or name-only searches.")
                    for (p in list) Panel {
                        Text(p.name)
                        if (mode != 2) {
                            if (p.email.isNotBlank()) Text(p.email)
                            DialNumbers(p)
                        }
                    }
                }
        } else
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(profile?.title ?: "Android account directory", style = type.headlineSmall)
                Text(
                    "Search a directory already provided by an account app on this device. The search goes to the selected provider. Linking Phone is optional."
                )
                if (!granted)
                    Button({ permission.launch(Manifest.permission.READ_CONTACTS) }) {
                        Text("Allow contacts access")
                    }
                if (link != null)
                    sources.orEmpty().forEach { item ->
                        FilterChip(
                            item == source,
                            {
                                if (!busy) {
                                    selected = item
                                    message = ""
                                }
                            },
                            { Text(item.label) },
                        )
                    }
                if (link != null && source != null) Button({ link(source) }) { Text("Add account") }
                else if (source != null && !busy) {
                    if (!source.export) Text("This directory allows viewing only.")
                    Choices(listOf("Email", "Number", "Name only"), mode) {
                        mode = it
                        message = ""
                    }
                    Field("Search by name", term) { term = it }
                    Button(
                        {
                            busy = true
                            val index = mode
                            val query = term
                            val label =
                                "Android directory · " + listOf("Email", "Phone", "Name")[index]
                            scope.launch {
                                try {
                                    val value =
                                        withContext(Dispatchers.IO) {
                                            ctx.lookup(source, query, index).distinctBy {
                                                it.saveKey()
                                            }
                                        }
                                    results = value
                                    message = "Received ${value.size} contacts"
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (_: UnsupportedOperationException) {
                                    message = "Lookup unsupported. Try Name only."
                                } catch (e: Exception) {
                                    message = diagnostic(e)
                                } finally {
                                    busy = false
                                }
                                ctx.record(label, message)
                            }
                        },
                        Modifier.fillMaxWidth(),
                        enabled = !busy && term.trim().length in 2..256,
                    ) {
                        Text("Search directory")
                    }
                }
                if (busy) LinearProgressIndicator()
                if (message.isNotBlank()) Text(message, style = type.bodyMedium)
            }
    }
}
