package com.mehrshadmatinfar.sparecontacts

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mehrshadmatinfar.sparecontacts.data.SpareContact
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun Choices(labels: List<String>, index: Int, select: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().background(colors.surfaceContainer, CircleShape).padding(4.dp)) {
        labels.forEachIndexed { i, label ->
            val on = i == index
            Surface(
                onClick = { select(i) },
                modifier = Modifier.weight(1f),
                shape = CircleShape,
                color = if (on) colors.primary else colors.surfaceContainer,
                contentColor = if (on) colors.onPrimary else colors.onSurfaceVariant,
            ) {
                Box(Modifier.heightIn(min = 44.dp), contentAlignment = Alignment.Center) {
                    Text(label, style = type.labelLarge, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
fun Field(
    label: String,
    value: String,
    input: KeyboardType = KeyboardType.Text,
    lines: Int = 1,
    change: (String) -> Unit,
) {
    OutlinedTextField(
        value,
        change,
        Modifier.fillMaxWidth(),
        label = { Text(label) },
        shape = MaterialTheme.shapes.large,
        singleLine = lines == 1,
        minLines = lines,
        keyboardOptions = KeyboardOptions(keyboardType = input),
    )
}

private fun Birthday.input() =
    listOfNotNull(
            year?.toString(),
            month.toString().padStart(2, '0'),
            day.toString().padStart(2, '0'),
        )
        .joinToString("-")

@Composable
fun EditPerson(vm: Book, p: SpareContact, people: List<SpareContact>) {
    val ctx = LocalContext.current
    var date by rememberSaveable { mutableStateOf(p.birthday?.input().orEmpty()) }
    val calendar = CalendarType.valueOf(p.birthCalendar)
    val birth = parseBirth(date, calendar)
    val validDate =
        date.isBlank() || (birth != null && (birth.year == null || birth.civil() <= vm.today))
    val picker =
        rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
            if (uri != null)
                vm.runTask("Choose a smaller photo in JPEG, PNG or WebP format.") {
                    val image = withContext(Dispatchers.IO) { ctx.photo(uri) }
                    vm.draft = vm.draft?.copy(photo = image)
                }
        }
    Scaffold(
        topBar = {
            Bar(if (p.id == 0L) "New contact" else "Edit contact", vm::back) {
                Button(
                    { vm.save(p.withBirthday(birth)) },
                    Modifier.padding(end = 12.dp),
                    enabled = p.name.isNotBlank() && validDate && !vm.busy,
                ) {
                    Text("Save")
                }
            }
        }
    ) { padding ->
        Column(
            Modifier.fillMaxSize()
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Avatar(p, 76.dp)
                TextButton({ picker.launch("image/*") }) {
                    Text(if (p.photo == null) "Add photo" else "Change photo")
                }
                if (p.photo != null)
                    IconButton({ vm.draft = p.copy(photo = null) }) {
                        Icon(Icons.Rounded.Close, "Remove photo")
                    }
                Spacer(Modifier.weight(1f))
                IconToggleButton(p.favorite, { vm.draft = p.copy(favorite = it) }) {
                    Icon(
                        if (p.favorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                        "Favorite",
                    )
                }
            }
            Panel {
                Field("Name", p.name) { vm.draft = p.copy(name = it) }
                Field("Nickname", p.nickname) { vm.draft = p.copy(nickname = it) }
                Field("Job", p.job) { vm.draft = p.copy(job = it) }
                val numbers = p.phone.split("\n")
                numbers.forEachIndexed { i, n ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) {
                            Field(
                                if (i == 0) "Phone" else "Another phone",
                                n,
                                KeyboardType.Phone,
                            ) { number ->
                                vm.draft =
                                    p.copy(
                                        phone =
                                            numbers
                                                .toMutableList()
                                                .apply { set(i, number.replace("\n", "")) }
                                                .joinToString("\n")
                                    )
                            }
                        }
                        if (numbers.size > 1)
                            IconButton({
                                vm.draft =
                                    p.copy(
                                        phone =
                                            numbers
                                                .filterIndexed { index, _ -> index != i }
                                                .joinToString("\n")
                                    )
                            }) {
                                Icon(Icons.Rounded.RemoveCircleOutline, "Remove number")
                            }
                    }
                }
                TextButton(
                    { vm.draft = p.copy(phone = p.phone + "\n") },
                    enabled = numbers.last().isNotBlank(),
                ) {
                    Text("+ Add number")
                }
                Field("Email", p.email, KeyboardType.Email) { vm.draft = p.copy(email = it) }
                if (p.id > 0) {
                    Text("Address book", style = type.labelMedium)
                    Choices(listOf("Spare", "Company"), if (p.company) 1 else 0) {
                        vm.draft = p.copy(company = it == 1)
                    }
                }
                Field("Category", p.category) { vm.draft = p.copy(category = it) }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(
                        (people.filter { it.company == p.company }.map { it.category } +
                                listOf("Services", "Shops", "Work", "Other"))
                            .distinct()
                    ) { cat ->
                        FilterChip(
                            p.category == cat,
                            { vm.draft = p.copy(category = cat) },
                            { Text(cat) },
                        )
                    }
                }
            }
            Section("Birthday")
            Panel {
                Choices(CalendarType.entries.map { it.label }, calendar.ordinal) { i ->
                    val target = CalendarType.entries[i]
                    val converted = birth?.convert(target)
                    if (converted != null) date = converted.input()
                    vm.draft = p.copy(birthCalendar = target.name)
                }
                Field("YYYY-MM-DD or MM-DD", date) { date = it }
                if (!validDate)
                    Text(
                        "Enter a valid birthday, for example " +
                            if (calendar == CalendarType.JALALI) "1378-06-15." else "1999-09-06.",
                        color = colors.error,
                    )
                else if (birth?.convert(calendar.other) != null)
                    Text(
                        "${calendar.other.label} · ${birth.convert(calendar.other)?.label()}",
                        color = colors.primary,
                    )
                else
                    Text(
                        "Include the year for conversion. Without it, reminders follow the calendar you choose here.",
                        style = type.bodySmall,
                    )
            }
            Section("Social profiles and notes")
            Panel {
                Field("Instagram username", p.instagram) { vm.draft = p.copy(instagram = it) }
                Field("Telegram username", p.telegram) { vm.draft = p.copy(telegram = it) }
                Field("Notes", p.notes, lines = 3) { vm.draft = p.copy(notes = it) }
            }
            Spacer(Modifier.height(36.dp))
        }
    }
}

@Composable
fun Option(icon: ImageVector, title: String, sub: String = "", onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .clickable(onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(icon, null, tint = colors.primary)
        Column(Modifier.weight(1f)) {
            Text(title, style = type.titleMedium)
            if (sub.isNotBlank()) Text(sub, style = type.bodySmall, color = colors.onSurfaceVariant)
        }
        Icon(Icons.Rounded.ChevronRight, null, tint = colors.onSurfaceVariant)
    }
}

@Composable
fun Details(vm: Book, p: SpareContact) {
    val ctx = LocalContext.current
    var share by remember { mutableStateOf(false) }
    var delete by remember { mutableStateOf(false) }
    Scaffold(
        topBar = {
            Bar("Contact", vm::back) {
                IconButton({ share = true }) { Icon(Icons.Rounded.Share, "Share") }
                if (p.id > 0) IconButton({ vm.draft = p }) { Icon(Icons.Rounded.Edit, "Edit") }
            }
        }
    ) { padding ->
        Column(
            Modifier.fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Avatar(p, 102.dp)
            Text(p.name, style = type.headlineMedium, fontWeight = FontWeight.Bold)
            if (p.nickname.isNotBlank()) Text(p.nickname, style = type.titleMedium)
            if (p.job.isNotBlank()) Text(p.job, color = colors.onSurfaceVariant)
            Text(
                (if (p.favorite) "★  " else "") +
                    (if (p.company) "Company · " else "") +
                    p.category,
                color = colors.primary,
            )
            p.numbers.forEach { n ->
                Panel {
                    Text(n, style = type.titleLarge, modifier = Modifier.clickable { ctx.dial(n) })
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
                        @Composable
                        fun Action(label: String, icon: ImageVector, action: () -> Unit) {
                            Column(
                                Modifier.clickable(onClick = action).padding(vertical = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Icon(icon, null, tint = colors.primary)
                                Text(label, style = type.labelMedium)
                            }
                        }
                        Action("Call", Icons.Rounded.Call) { ctx.dial(n) }
                        Action("SMS", Icons.Rounded.Sms) { ctx.sms(n) }
                        Action("WhatsApp", Icons.AutoMirrored.Rounded.Chat) { ctx.social(n, true) }
                        Action("Telegram", Icons.AutoMirrored.Rounded.Send) { ctx.social(n, false) }
                    }
                }
            }
            if (p.email.isNotBlank() || p.instagram.isNotBlank() || p.telegram.isNotBlank())
                Panel {
                    if (p.email.isNotBlank())
                        Option(Icons.Rounded.Email, p.email) {
                            ctx.open("mailto:" + Uri.encode(p.email), Intent.ACTION_SENDTO)
                        }
                    if (p.instagram.isNotBlank())
                        Option(Icons.Rounded.CameraAlt, "Instagram", "@${p.instagram}") {
                            ctx.open("https://www.instagram.com/${Uri.encode(p.instagram)}/")
                        }
                    if (p.telegram.isNotBlank())
                        Option(Icons.AutoMirrored.Rounded.Send, "Telegram", "@${p.telegram}") {
                            ctx.open("https://t.me/${Uri.encode(p.telegram)}")
                        }
                }
            p.birthday?.let { b ->
                Panel {
                    Text("Birthday", style = type.titleMedium)
                    Text(
                        b.persianSigns(),
                        style = type.bodyMedium.copy(textDirection = TextDirection.Rtl),
                    )
                    for (cal in listOf(b.type, b.type.other)) {
                        val anchor = b.convert(cal) ?: continue
                        Text("${cal.label} · ${anchor.label()}", color = colors.primary)
                        val next = b.next(vm.today, cal)
                        val age =
                            anchor.year
                                ?.let { " · Turns ${fromDate(next,cal).year!! - it}" }
                                .orEmpty()
                        Text(
                            "Next on ${fromDate(next, CalendarType.GREGORIAN).label()}$age",
                            style = type.bodyMedium,
                        )
                    }
                    if (b.year == null)
                        Text(
                            "Add a birth year to compare both anniversaries.",
                            style = type.bodySmall,
                        )
                }
            }
            if (p.notes.isNotBlank())
                Panel {
                    Text("Notes", style = type.titleMedium)
                    Text(p.notes)
                }
            if (p.id > 0)
                TextButton({ delete = true }) { Text("Delete contact", color = colors.error) }
        }
    }
    if (delete)
        AlertDialog(
            onDismissRequest = { delete = false },
            title = { Text("Delete ${p.name}?") },
            text = { Text("This removes the copy in Spare Contacts only.") },
            confirmButton = {
                TextButton({
                    delete = false
                    vm.delete(p)
                }) {
                    Text("Delete", color = colors.error)
                }
            },
            dismissButton = { TextButton({ delete = false }) { Text("Cancel") } },
        )
    if (share)
        AlertDialog(
            onDismissRequest = { share = false },
            title = { Text("Share contact") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    p.numbers.forEach { n ->
                        Option(Icons.Rounded.Call, n, "Number only") {
                            share = false
                            ctx.shareText(n)
                        }
                    }
                    Option(
                        Icons.Rounded.ContactPage,
                        "vCard (.vcf)",
                        "Contact fields without notes or photo",
                    ) {
                        share = false
                        ctx.shareFile(Transfer.card(p).toByteArray(), false)
                    }
                    Option(Icons.Rounded.DataObject, "JSON", "Includes private notes and photo") {
                        share = false
                        ctx.shareFile(Transfer.export(listOf(p)), true)
                    }
                }
            },
            confirmButton = { TextButton({ share = false }) { Text("Cancel") } },
        )
}

@Composable
fun Dates(vm: Book, people: List<SpareContact>) {
    val cal = vm.display
    val list = remember(people, cal, vm.today) { upcoming(people, vm.today, cal) }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Choices(CalendarType.entries.map { it.label }, cal.ordinal) {
                vm.display = CalendarType.entries[it]
            }
        }
        if (list.isEmpty())
            item {
                Empty(
                    "No birthdays yet",
                    "Add a birthday to a spare contact or link your phone contacts.",
                    Icons.Rounded.Cake,
                    "Phone contacts",
                ) {
                    vm.page = Page.Phone
                }
            }
        else {
            item { Section("Upcoming · ${cal.label}") }
            for ((month, events) in list.groupBy { it.monthHeading(cal) }) {
                item(key = month) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            month,
                            style = type.titleMedium,
                            color = colors.primary,
                            fontWeight = FontWeight.Bold,
                        )
                        HorizontalDivider(Modifier.weight(1f))
                    }
                }
                items(events, key = { it.person.id }) { e ->
                    val b = e.person.birthday!!
                    val date = fromDate(e.date, cal)
                    Surface(
                        onClick = { vm.selected = e.person.id },
                        shape = shape,
                        color =
                            if (e.days == 0L) colors.tertiaryContainer
                            else colors.surfaceContainerLow,
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Avatar(e.person, if (e.days == 0L) 56.dp else 48.dp, gold = false)
                            Column(Modifier.weight(1f)) {
                                Text(
                                    e.person.name,
                                    style = type.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    date.label() +
                                        if (e.person.id < 0) " · Phone"
                                        else if (e.person.company) " · Company" else "",
                                    style = type.bodyMedium,
                                )
                                Text(
                                    e.ageLabel(cal),
                                    style = type.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    b.persianSigns(),
                                    style = type.bodySmall.copy(textDirection = TextDirection.Rtl),
                                    color = colors.onSurfaceVariant,
                                )
                                if (b.year == null)
                                    Text("Based on ${b.type.label}", style = type.bodySmall)
                                else {
                                    val alt = b.next(vm.today, cal.other)
                                    if (alt != e.date)
                                        Text(
                                            "${cal.other.label} anniversary · ${fromDate(alt,cal.other).label()}",
                                            style = type.bodySmall,
                                        )
                                }
                            }
                            Text(e.countdown, style = type.labelLarge)
                        }
                    }
                }
            }
        }
    }
}
