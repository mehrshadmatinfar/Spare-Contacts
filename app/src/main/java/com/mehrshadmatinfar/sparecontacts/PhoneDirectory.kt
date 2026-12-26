package com.mehrshadmatinfar.sparecontacts

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.ContactsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.mehrshadmatinfar.sparecontacts.data.SpareContact
import kotlinx.coroutines.*

private const val LINK = "linkedPhone"
val Context.phoneLinked: Boolean
    get() =
        settings.getBoolean(LINK, false) &&
            checkSelfPermission(Manifest.permission.READ_CONTACTS) ==
                PackageManager.PERMISSION_GRANTED

val LocalPhoneRevision = compositionLocalOf { 0 }

// Phone IDs are negative in the UI. Only private Room rows have positive IDs.
class PhoneDirectory(private val app: Application, private val scope: CoroutineScope) {
    var people by mutableStateOf(emptyList<SpareContact>())
        private set

    var linked by mutableStateOf(false)
        private set

    var loading by mutableStateOf(false)
        private set

    var problem by mutableStateOf<String?>(null)
        private set

    var revision by mutableIntStateOf(0)
        private set

    private var pending: Job? = null
    private var watching = false
    private val observer =
        object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                if (watching) reload(350)
            }
        }

    fun link(enabled: Boolean) {
        app.settings.edit().putBoolean(LINK, enabled).apply()
        reconnect()
        app.refresh()
    }

    fun reconnect() {
        linked = app.phoneLinked
        if (!linked) {
            close()
            people = emptyList()
            loading = false
            return
        }
        if (!watching) {
            try {
                app.contentResolver.registerContentObserver(
                    ContactsContract.AUTHORITY_URI,
                    true,
                    observer,
                )
                watching = true
            } catch (_: SecurityException) {
                link(false)
                return
            }
        }
        reload(0)
    }

    private fun reload(debounce: Long) {
        pending?.cancel()
        loading = true
        pending =
            scope.launch {
                delay(debounce)
                try {
                    val latest = withContext(Dispatchers.IO) { app.phoneBook() }
                    people = if (app.phoneLinked) latest else emptyList()
                    revision++
                    problem = null
                    app.refresh()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: SecurityException) {
                    link(false)
                } catch (_: Exception) {
                    problem = "Unable to read Android contacts. Check access and try again."
                } finally {
                    if (isActive) loading = false
                }
            }
    }

    fun close() {
        pending?.cancel()
        if (watching) app.contentResolver.unregisterContentObserver(observer)
        watching = false
    }
}

@Composable
fun PhonePage(vm: Book) {
    val permission =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) vm.phone.link(true)
            else
                vm.error =
                    "Allow Contacts in Android settings to show phone birthdays. Your spare contacts work without this permission."
        }
    if (vm.phone.linked) Directory(vm, vm.phone.people)
    else
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 36.dp)) {
            Empty(
                "Phone contacts",
                "See your Android contacts here and include their birthdays and photos in reminders and widgets. They stay separate from Spare and its backups.",
                Icons.Rounded.Contacts,
                "Link phone contacts",
            ) {
                permission.launch(Manifest.permission.READ_CONTACTS)
            }
        }
}
