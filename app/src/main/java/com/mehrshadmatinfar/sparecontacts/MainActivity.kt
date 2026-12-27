package com.mehrshadmatinfar.sparecontacts

import android.app.Application
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import androidx.lifecycle.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mehrshadmatinfar.sparecontacts.data.*
import java.time.LocalDate
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

class MainActivity : ComponentActivity() {
    private val vm by viewModels<Book> { ViewModelProvider.AndroidViewModelFactory(application) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) vm.route(intent)
        reschedule()
        refresh()
        setContent { App(vm) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        vm.route(intent)
    }

    override fun onResume() {
        super.onResume()
        vm.today = LocalDate.now()
        vm.phone.reconnect()
    }
}

enum class Page(val title: String, val icon: ImageVector) {
    People("Spare", Icons.Rounded.PeopleAlt),
    Phone("Phone", Icons.Rounded.Contacts),
    Dates("Birthdays", Icons.Rounded.Cake),
    Mail("Directory", Icons.Rounded.Business),
    Settings("Settings", Icons.Rounded.Settings),
}

enum class Mode {
    System,
    Light,
    Dark,
}

class Book(private val app: Application) : AndroidViewModel(app) {
    private val dao = ContactsDatabase.get(app).contacts()
    val people =
        dao.observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    internal val accounts = AccountBook(app)

    init {
        viewModelScope.launch { accounts.load() }
    }

    var accountsOpen by mutableStateOf(false)
    internal var restoreProfiles by mutableStateOf<List<CompanyAccount>>(emptyList())
    var directoryId by mutableStateOf<String?>(null)
    var directoryResults by mutableStateOf<List<SpareContact>?>(null)

    fun openDirectory(id: String, rows: List<SpareContact>? = null) {
        accountsOpen = false
        companyDirectory(false)
        directoryId = id
        directoryResults = rows
    }

    fun manageAccounts() {
        directoryId = null
        directoryResults = null
        companyOpen = false
        page = Page.Settings
        accountsOpen = true
    }

    val phone = PhoneDirectory(app, viewModelScope)

    override fun onCleared() {
        phone.close()
    }

    var phoneAll by mutableStateOf(false)
    var phoneQuery by mutableStateOf("")
    var page by mutableStateOf(Page.People)
    var selected by mutableLongStateOf(0L)
    var draft by mutableStateOf<SpareContact?>(null)
    var importing by mutableStateOf(false)
    var preview by mutableStateOf<List<SpareContact>?>(null)
    var today by mutableStateOf(LocalDate.now())
    var mode by mutableStateOf(Mode.valueOf(app.settings.getString("mode", "System")!!))
    var calendar by mutableStateOf(app.calendar)
    var display by mutableStateOf(calendar)
    var alerts by mutableStateOf(app.settings.getBoolean("alerts", false))
    var busy by mutableStateOf(false)
    var query by mutableStateOf("")
    var filter by mutableStateOf<String?>(null)
    var companyOpen by mutableStateOf(false)

    fun companyDirectory(open: Boolean, category: String? = null) {
        directoryId = null
        directoryResults = null
        companyOpen = open
        query = ""
        favorites = false
        filter = category
        page = Page.Mail
    }

    var favorites by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)

    fun route(intent: Intent) {
        if (intent.action?.startsWith("birthday.") != true) return
        accountsOpen = false
        directoryId = null
        directoryResults = null
        display = CalendarType.entries.find { it.name == intent.getStringExtra("type") } ?: calendar
        if (companyOpen) companyDirectory(false)
        page = Page.Dates
        selected = intent.getLongExtra("contact", 0L)
    }

    fun back() {
        when {
            draft != null -> draft = null
            preview != null -> {
                preview = null
                restoreProfiles = emptyList()
            }
            importing -> importing = false
            selected != 0L -> selected = 0L
            accountsOpen -> accountsOpen = false
            page == Page.Mail && companyOpen -> companyDirectory(false)
            else -> page = Page.People
        }
    }

    fun update(mode: Mode = this.mode, type: CalendarType = calendar, reminders: Boolean = alerts) {
        this.mode = mode
        if (calendar != type) display = type
        calendar = type
        alerts = reminders
        app.settings
            .edit()
            .putString("mode", mode.name)
            .putString("calendar", type.name)
            .putBoolean("alerts", alerts)
            .apply()
        app.reschedule()
        app.refresh()
    }

    fun runTask(failure: String, work: suspend () -> Unit) {
        if (busy) return
        busy = true
        viewModelScope.launch {
            try {
                work()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                error = failure
            } finally {
                busy = false
            }
        }
    }

    fun save(person: SpareContact) =
        runTask("Couldn’t save. Check field lengths and available space.") {
            require(person.id >= 0)
            dao.upsert(person.clean())
            draft = null
            filter = null
            query = ""
            favorites = false
            app.refresh()
        }

    fun delete(person: SpareContact) =
        runTask("Couldn’t delete this contact.") {
            require(person.id > 0)
            dao.delete(person.id)
            selected = 0
            filter = null
            app.refresh()
        }

    fun insert(list: List<SpareContact>, includeAccounts: Boolean = false) =
        runTask("Import interrupted. Check Accounts and retry any remaining entries.") {
            val added = if (includeAccounts) accounts.restore(restoreProfiles) else 0
            if (list.isNotEmpty()) dao.insertAll(list.map { it.clean().copy(id = 0) })
            restoreProfiles = emptyList()
            preview = null
            importing = false
            page = Page.People
            query = ""
            filter = null
            favorites = false
            app.refresh()
            app.toast("Imported ${list.size} contacts · $added accounts")
        }

    fun saveDirectory(list: List<SpareContact>, category: String) =
        runTask("Couldn’t save contacts. Check the category and available space.") {
            val seen =
                dao.all()
                    .filter { it.company && it.category.equals(category.trim(), true) }
                    .mapTo(mutableSetOf()) { it.saveKey() }
            val fresh =
                list
                    .filter { seen.add(it.saveKey()) }
                    .map { it.copy(id = 0, company = true, category = category.trim()).clean() }
            if (fresh.isNotEmpty()) {
                dao.insertAll(fresh)
                app.settings.edit().putString("lastCategory", category.trim()).apply()
                app.refresh()
            }
            app.toast("Saved ${fresh.size} · ${list.size-fresh.size} already in this category")
        }

    fun review(list: List<SpareContact>) {
        if (list.isEmpty() && restoreProfiles.isEmpty()) error = "No supported contacts were found."
        else preview = list
    }
}

private val light =
    lightColorScheme(
        primary = Color(0xff155cc1),
        onPrimary = Color.White,
        primaryContainer = Color(0xffd9e7ff),
        onPrimaryContainer = Color(0xff103c79),
        background = Color(0xfff5f8ff),
        surface = Color(0xfff5f8ff),
        surfaceContainer = Color(0xffebf1fb),
        surfaceContainerLow = Color.White,
        surfaceContainerHigh = Color(0xffe4edfb),
        onSurface = Color(0xff142640),
        onBackground = Color(0xff142640),
        onSurfaceVariant = Color(0xff465971),
        secondaryContainer = Color(0xffd5e6ff),
        onSecondaryContainer = Color(0xff0a438d),
        tertiaryContainer = Color(0xffffe59a),
        onTertiaryContainer = Color(0xff573f00),
        outlineVariant = Color(0xffccd6e6),
    )
private val dark =
    darkColorScheme(
        primary = Color(0xffa9cbff),
        onPrimary = Color(0xff002f66),
        primaryContainer = Color(0xff194783),
        onPrimaryContainer = Color(0xffd8e8ff),
        background = Color(0xff0d1521),
        surface = Color(0xff0d1521),
        surfaceContainer = Color(0xff182539),
        surfaceContainerLow = Color(0xff152133),
        surfaceContainerHigh = Color(0xff20304a),
        onSurface = Color(0xffecf3ff),
        onBackground = Color(0xffecf3ff),
        onSurfaceVariant = Color(0xffb5c7dd),
        secondaryContainer = Color(0xff243f67),
        onSecondaryContainer = Color(0xffddecff),
        tertiaryContainer = Color(0xff594518),
        onTertiaryContainer = Color(0xffffe59a),
        outlineVariant = Color(0xff344760),
    )
val colors
    @Composable get() = MaterialTheme.colorScheme
val type
    @Composable get() = MaterialTheme.typography
val shape = RoundedCornerShape(24.dp)

@Composable
fun App(vm: Book) {
    val people by vm.people.collectAsStateWithLifecycle()
    val night = vm.mode == Mode.Dark || (vm.mode == Mode.System && isSystemInDarkTheme())
    val activity = androidx.activity.compose.LocalActivity.current as? ComponentActivity
    LaunchedEffect(night) {
        val bar = if (night) SystemBarStyle.dark(0) else SystemBarStyle.light(0, 0x66111111)
        activity?.enableEdgeToEdge(bar, bar)
    }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60000)
            vm.today = LocalDate.now()
        }
    }
    MaterialTheme(colorScheme = if (night) dark else light) {
        BackHandler(
            vm.page != Page.People ||
                vm.selected != 0L ||
                vm.draft != null ||
                vm.importing ||
                vm.preview != null ||
                vm.busy
        ) {
            if (!vm.busy) vm.back()
        }
        CompositionLocalProvider(LocalPhoneRevision provides vm.phone.revision) {
            Surface(Modifier.fillMaxSize()) {
                val draft = vm.draft
                val current =
                    (if (vm.selected < 0) vm.phone.people else people).find { it.id == vm.selected }
                val preview = vm.preview
                when {
                    preview != null -> Preview(vm, preview, people)
                    vm.importing -> Imports(vm)
                    vm.accountsOpen -> AccountSettings(vm)
                    draft != null -> EditPerson(vm, draft, people)
                    current != null -> Details(vm, current)
                    else -> Home(vm, people)
                }
                if (vm.busy)
                    Box(
                        Modifier.fillMaxSize()
                            .background(Color.Black.copy(alpha = .22f))
                            .clickable {},
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator()
                    }
            }
        }
        vm.error?.let { message ->
            AlertDialog(
                onDismissRequest = { vm.error = null },
                title = { Text("Spare Contact") },
                text = { Text(message) },
                confirmButton = { TextButton({ vm.error = null }) { Text("OK") } },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Bar(title: String, back: (() -> Unit)? = null, actions: @Composable RowScope.() -> Unit = {}) {
    TopAppBar(
        title = {
            Text(
                title,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        navigationIcon = {
            if (back != null)
                IconButton(back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
        },
        actions = actions,
    )
}

@Composable
private fun Home(vm: Book, people: List<SpareContact>) {
    Scaffold(
        topBar = {
            if (vm.page == Page.Dates || vm.page == Page.Settings) Bar(vm.page.title)
            else if (vm.page == Page.Mail && vm.companyOpen) Bar("Company contacts", vm::back)
        },
        bottomBar = {
            NavigationBar {
                for (p in Page.entries) NavigationBarItem(
                    vm.page == p,
                    {
                        if (vm.companyOpen || vm.directoryId != null) vm.companyDirectory(false)
                        vm.page = p
                    },
                    icon = { Icon(p.icon, null) },
                    modifier = Modifier.testTag("tab-" + p.name),
                    label = { Text(p.title) },
                )
            }
        },
        floatingActionButton = {
            if (vm.page == Page.People)
                ExtendedFloatingActionButton(
                    text = { Text("Add contact") },
                    icon = { Icon(Icons.Rounded.Add, null) },
                    onClick = {
                        vm.draft =
                            SpareContact(
                                name = "",
                                category = vm.filter ?: "Other",
                                birthCalendar = vm.calendar.name,
                            )
                    },
                    containerColor = colors.primary,
                    contentColor = colors.onPrimary,
                )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp)) {
            when (vm.page) {
                Page.People -> Directory(vm, remember(people) { people.filterNot { it.company } })
                Page.Dates ->
                    Dates(
                        vm,
                        remember(people, vm.phone.people) {
                            birthdaySources(people, vm.phone.people)
                        },
                    )
                Page.Phone -> PhonePage(vm)
                Page.Mail ->
                    if (vm.companyOpen)
                        Directory(vm, remember(people) { people.filter { it.company } })
                    else MailPage(vm)
                Page.Settings -> Settings(vm, people)
            }
        }
    }
}

@Composable
fun Avatar(person: SpareContact, size: Dp = 48.dp, gold: Boolean = person.favorite) {
    val context = LocalContext.current
    val revision = if (person.id < 0) LocalPhoneRevision.current else 0
    val image by
        produceState<android.graphics.Bitmap?>(null, person.photo, person.id, revision) {
            value = null
            value = withContext(Dispatchers.IO) { context.avatarBitmap(person, 256) }
        }
    Box(
        Modifier.size(size)
            .clip(CircleShape)
            .background(if (gold) colors.tertiaryContainer else colors.primaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        val bitmap = image
        if (bitmap != null)
            Image(
                bitmap.asImageBitmap(),
                null,
                Modifier.fillMaxSize(),
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
            )
        else
            Text(
                person.initials().ifBlank { "+" },
                fontSize = (size.value * .35f).sp,
                fontWeight = FontWeight.SemiBold,
                color = if (gold) colors.onTertiaryContainer else colors.onPrimaryContainer,
            )
    }
}

@Composable
fun Section(label: String) {
    Text(
        label,
        style = type.labelLarge,
        color = colors.primary,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(start = 6.dp, top = 12.dp, bottom = 4.dp),
    )
}

@Composable
fun Panel(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(shape).background(colors.surfaceContainerLow).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = content,
    )
}

@Composable
fun Empty(
    title: String,
    text: String,
    icon: ImageVector,
    action: String? = null,
    onClick: () -> Unit = {},
) {
    Column(
        Modifier.fillMaxWidth().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            icon,
            null,
            Modifier.size(72.dp).background(colors.primaryContainer, CircleShape).padding(19.dp),
            tint = colors.primary,
        )
        Text(
            title,
            style = type.titleLarge,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
        )
        Text(
            text,
            style = type.bodyMedium,
            textAlign = TextAlign.Center,
            color = colors.onSurfaceVariant,
        )
        if (action != null) OutlinedButton(onClick) { Text(action) }
    }
}

@Composable
fun Directory(vm: Book, people: List<SpareContact>) {
    val context = LocalContext.current
    val device = vm.page == Page.Phone
    val query = if (device) vm.phoneQuery else vm.query
    fun search(q: String) {
        if (device) vm.phoneQuery = q else vm.query = q
    }
    val categories = remember(people) { people.map { it.category }.distinct().sorted() }
    val visible =
        remember(people, query, vm.filter, vm.favorites, device, vm.phoneAll) {
            people
                .filter { p ->
                    (!device || vm.phoneAll || p.phone.isNotBlank() || p.birthDay != null) &&
                        (device ||
                            ((!vm.favorites || p.favorite) &&
                                (vm.filter == null || vm.filter == p.category))) &&
                        p.matchesSearch(query)
                }
                .sortedByDescending { it.favorite }
        }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 98.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        item {
            Row(
                Modifier.fillMaxWidth().padding(top = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextField(
                    query,
                    ::search,
                    Modifier.weight(1f),
                    singleLine = true,
                    shape = CircleShape,
                    placeholder = { Text("Search by name or number") },
                    leadingIcon = { Icon(Icons.Rounded.Search, null) },
                    trailingIcon = {
                        if (query.isNotEmpty())
                            IconButton({ search("") }) { Icon(Icons.Rounded.Close, "Clear") }
                    },
                    colors =
                        TextFieldDefaults.colors(
                            focusedContainerColor = colors.surfaceContainerHigh,
                            unfocusedContainerColor = colors.surfaceContainer,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                        ),
                )
                if (vm.page == Page.People)
                    IconButton({ vm.importing = true }) {
                        Icon(Icons.Rounded.PersonAddAlt1, "Import contacts", tint = colors.primary)
                    }
            }
        }
        if (device)
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Phone contacts · ${visible.size}",
                        Modifier.weight(1f),
                        style = type.titleSmall,
                        color = colors.primary,
                    )
                    TextButton({
                        vm.phone.link(false)
                        vm.phoneQuery = ""
                    }) {
                        Text("Disconnect")
                    }
                }
            }
        if (device)
            item {
                Choices(listOf("Numbers & birthdays", "All contacts"), if (vm.phoneAll) 1 else 0) {
                    vm.phoneAll = it == 1
                }
            }
        if (!device && people.isNotEmpty())
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        FilterChip(
                            vm.filter == null && !vm.favorites,
                            {
                                vm.filter = null
                                vm.favorites = false
                            },
                            { Text("All · ${people.size}") },
                        )
                    }
                    item {
                        FilterChip(
                            vm.favorites,
                            {
                                vm.favorites = !vm.favorites
                                vm.filter = null
                            },
                            { Text("Favorites") },
                            leadingIcon = { Icon(Icons.Rounded.Star, null, Modifier.size(16.dp)) },
                        )
                    }
                    items(categories) { category ->
                        FilterChip(
                            vm.filter == category,
                            {
                                vm.filter = category.takeUnless { it == vm.filter }
                                vm.favorites = false
                            },
                            {
                                Text(
                                    category,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.widthIn(max = 180.dp),
                                )
                            },
                        )
                    }
                }
            }
        if (device && people.isEmpty())
            item {
                if (vm.phone.loading) LinearProgressIndicator()
                else
                    Empty(
                        "No phone contacts",
                        vm.phone.problem ?: "Your Android contacts will appear here.",
                        Icons.Rounded.Contacts,
                        "Refresh",
                    ) {
                        vm.phone.reconnect()
                    }
            }
        else if (people.isEmpty() && vm.page == Page.Mail)
            item {
                Empty(
                    "No company contacts",
                    "Save a result from Directory to see it here.",
                    Icons.Rounded.Business,
                    "Find contacts",
                ) {
                    vm.companyDirectory(false)
                }
            }
        else if (people.isEmpty())
            item {
                Spacer(Modifier.height(24.dp))
                Empty(
                    "Your separate address book",
                    "Save a barber, a repair shop, or anyone else here. New entries stay out of your phone’s contact list.",
                    Icons.Rounded.Lock,
                    "Import contacts",
                ) {
                    vm.importing = true
                }
            }
        else if (visible.isEmpty())
            item {
                Empty("No matching contacts", "Try another name or number.", Icons.Rounded.Search)
            }
        items(visible, key = { it.id }) { p ->
            Row(
                Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(colors.surfaceContainerLow)
                    .clickable { vm.selected = p.id }
                    .padding(start = 14.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Avatar(p)
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(
                        p.name,
                        style = type.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        listOf(
                                if (device) p.job else p.category,
                                p.numbers.firstOrNull() ?: p.email,
                            )
                            .filter(String::isNotBlank)
                            .joinToString(" · "),
                        style = type.bodySmall,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (p.favorite)
                    Icon(
                        Icons.Rounded.Star,
                        "Favorite",
                        Modifier.size(18.dp),
                        tint = Color(0xffe3a100),
                    )
                p.numbers.firstOrNull()?.let { n ->
                    IconButton({ context.dial(n) }) {
                        Icon(Icons.Rounded.Call, "Call ${p.name}", tint = colors.primary)
                    }
                }
            }
        }
    }
}
