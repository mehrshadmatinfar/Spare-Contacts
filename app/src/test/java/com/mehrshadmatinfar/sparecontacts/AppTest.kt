package com.mehrshadmatinfar.sparecontacts

import android.graphics.Bitmap
import androidx.activity.compose.setContent
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import com.mehrshadmatinfar.sparecontacts.data.*
import java.io.File
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w412dp-h880dp-240dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AppTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    @org.junit.After
    fun cleanDatabase() {
        val database = ContactsDatabase.get(ui.activity)
        kotlinx.coroutines.runBlocking(kotlinx.coroutines.Dispatchers.IO) {
            database.clearAllTables()
        }
    }

    private fun capture(name: String) {
        val folder = System.getenv("SPARE_SNAPSHOTS") ?: return
        ui.waitForIdle()
        val bmp =
            ui.runOnIdle {
                val root = ui.activity.window.decorView
                Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888).also {
                    root.draw(android.graphics.Canvas(it))
                }
            }
        File(folder, "$name.png").outputStream().use {
            bmp.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    @Test
    fun addEditAndDeleteWithoutContactsPermission() {
        ui.onNodeWithText("Add contact", useUnmergedTree = true).performClick()
        ui.onNodeWithText("Name").performTextInput("Demo Haircut")
        ui.onNodeWithText("Nickname").performTextInput("Demo")
        ui.onNodeWithText("Job").performTextInput("Stylist")
        ui.onNodeWithText("Phone").performTextInput("+441234567890")
        ui.onNodeWithText("Save").performClick()
        ui.waitUntil(15000) {
            ui.onAllNodesWithText("Demo Haircut").fetchSemanticsNodes().isNotEmpty()
        }
        ui.onNodeWithText("Demo Haircut").performClick()
        ui.onNodeWithText("WhatsApp").assertExists()
        ui.onNodeWithText("Stylist").assertExists()
        ui.onNodeWithText("Demo").assertExists()
        ui.onNodeWithContentDescription("Edit").performClick()
        ui.onNodeWithText("Demo Haircut").performTextReplacement("Studio")
        ui.onNodeWithText("Save").performClick()
        ui.waitUntil(15000) { ui.onAllNodesWithText("Studio").fetchSemanticsNodes().isNotEmpty() }
        ui.waitUntil(15000) {
            ui.onAllNodesWithText("Delete contact").fetchSemanticsNodes().isNotEmpty()
        }
        ui.onNodeWithText("Delete contact").performScrollTo().performClick()
        ui.onNodeWithText("Delete").performClick()
        ui.waitUntil(15000) {
            ui.onAllNodesWithText("Studio").fetchSemanticsNodes().isEmpty() &&
                ui.onAllNodesWithTag("tab-People").fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun themesAndBirthdays() {
        val vm = ui.runOnIdle { ViewModelProvider(ui.activity)[Book::class.java] }
        val today = LocalDate.now()
        ui.runOnIdle {
            vm.insert(
                listOf("Arman", "Mina", "Kian", "Sara").mapIndexed { i, name ->
                    SpareContact(
                            name = name,
                            phone = "+44 7700 90000$i",
                            category = listOf("Barber", "Work", "Services", "Friends")[i],
                            favorite = i == 0,
                        )
                        .withBirthday(
                            fromDate(
                                today.plusDays(i.toLong()).minusYears(20),
                                CalendarType.GREGORIAN,
                            )
                        )
                }
            )
        }
        ui.waitUntil(15000) { ui.onAllNodesWithText("Arman").fetchSemanticsNodes().isNotEmpty() }
        ui.waitUntil(10000) { ui.runOnIdle { !vm.busy } }
        capture("contacts")
        ui.onNodeWithTag("tab-Settings").performClick()
        ui.onNodeWithText("Dark")
            .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        ui.runOnIdle {
            assertSame(ui.activity.application, vm.getApplication<android.app.Application>())
            assertEquals(Mode.Dark, vm.mode)
            assertEquals("Dark", ui.activity.settings.getString("mode", ""))
        }
        ui.onNodeWithTag("tab-Dates").performClick()
        ui.onNodeWithText("Today").assertExists()
        ui.onNodeWithText("Gregorian").assertExists()
        capture("birthdays")
        ui.onNodeWithText("Jalali").performClick()
        ui.onNodeWithText("Upcoming · Jalali").assertExists()
        ui.onNodeWithTag("tab-Settings").performClick()
        ui.onNodeWithText("Light")
            .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        ui.runOnIdle {
            assertEquals(Mode.Light, vm.mode)
            assertEquals("Light", ui.activity.settings.getString("mode", ""))
        }
    }

    @Test
    fun birthdayTilesInflateOnEachCalendar() {
        val today = LocalDate.of(2026, 1, 17)
        val people =
            (1..8).map { i ->
                SpareContact(
                        id = i.toLong(),
                        name =
                            listOf("Mina Karimi", "Arman Moradi", "Sara Nazari", "Kian Kamali")
                                .getOrNull(i - 1) ?: "Guest $i",
                    )
                    .withBirthday(Birthday(CalendarType.GREGORIAN, 2000, 1, 16 + i))
            }
        ui.runOnIdle {
            for (calendar in CalendarType.entries) {
                val events = upcoming(people, today, calendar)
                for ((width, height, count) in
                    listOf(
                        Triple(58, 60, 1),
                        Triple(320, 80, 4),
                        Triple(275, 64, 4),
                        Triple(132, 64, 2),
                        Triple(275, 140, 8),
                    )) {
                    val parent = android.widget.FrameLayout(ui.activity)
                    val widget =
                        renderWidget(ui.activity, calendar, events, width, height)
                            .apply(ui.activity, parent)
                    val top = widget.findViewById<android.widget.LinearLayout>(R.id.top)
                    val bottom = widget.findViewById<android.widget.LinearLayout>(R.id.bottom)
                    assertEquals(count, top.childCount + bottom.childCount)
                    fun px(dp: Int) = (dp * ui.activity.resources.displayMetrics.density).toInt()
                    fun exact(dp: Int) =
                        android.view.View.MeasureSpec.makeMeasureSpec(
                            px(dp),
                            android.view.View.MeasureSpec.EXACTLY,
                        )
                    widget.measure(exact(width), exact(height))
                    widget.layout(0, 0, px(width), px(height))
                    for (i in 0 until top.childCount) {
                        val person = top.getChildAt(i)
                        assertTrue(person.height > 0)
                        val photo = person.findViewById<android.widget.ImageView>(R.id.photo)
                        assertTrue(photo.height > 0 && photo.drawable != null)
                    }
                    if (calendar == CalendarType.GREGORIAN && width >= 275) {
                        assertTrue(top.getChildAt(0).height > top.getChildAt(1).height)
                        assertEquals(
                            "26",
                            top.getChildAt(0)
                                .findViewById<android.widget.TextView>(R.id.age)
                                .text
                                .toString(),
                        )
                    }
                    if (calendar == CalendarType.GREGORIAN && width != 275)
                        System.getenv("SPARE_SNAPSHOTS")?.let { folder ->
                            val bitmap =
                                Bitmap.createBitmap(
                                    px(width) * 2,
                                    px(height) * 2,
                                    Bitmap.Config.ARGB_8888,
                                )
                            widget.draw(android.graphics.Canvas(bitmap).apply { scale(2f, 2f) })
                            File(folder, "widget-$count.png").outputStream().use {
                                bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
                            }
                        }
                    assertEquals(
                        events.first().person.name,
                        top.getChildAt(0)
                            .findViewById<android.widget.TextView>(R.id.name)
                            .text
                            .toString(),
                    )
                    assertNotNull(
                        top.getChildAt(0)
                            .findViewById<android.widget.ImageView>(R.id.photo)
                            .drawable
                    )
                }
            }
        }
    }

    @Test
    fun providerChooserAndDirectorySetup() {
        val vm = ui.runOnIdle { ViewModelProvider(ui.activity)[Book::class.java] }
        ui.waitUntil(10000) { ui.runOnIdle { !vm.accounts.loading } }
        ui.onNodeWithTag("tab-Mail").performClick()
        ui.onNodeWithText("ActiveSync").assertDoesNotExist()
        ui.onNodeWithText("No connected accounts").assertIsDisplayed()
        capture("directory")
        ui.onNodeWithTag("tab-Settings").performClick()
        capture("settings")
        ui.onNodeWithText("Accounts").performClick()
        ui.onNodeWithText("Add account").performClick()
        ui.onNodeWithText("ActiveSync").assertIsDisplayed()
        capture("account-services")
        ui.onNodeWithText("ActiveSync").performClick()
        ui.onNodeWithText("Account name").performTextInput("Team")
        ui.onNodeWithContentDescription("Home").performClick()
        ui.onNodeWithText("Server or webmail URL")
            .performScrollTo()
            .performTextInput("https://work.example.org/owa/#path=/people")
        ui.onNodeWithText("Connect to https://work.example.org/Microsoft-Server-ActiveSync")
            .assertExists()
        ui.onNodeWithText("12.1").performScrollTo().performClick()
        ui.onNodeWithText("Sign in").assertIsNotEnabled()
        ui.onNodeWithText("Personal contacts").performScrollTo().performClick()
        ui.onNodeWithText("Sign in").assertIsNotEnabled()
        ui.onNodeWithText("Back").performClick()
        ui.onNodeWithText("Exchange Web Services").performClick()
        ui.onNodeWithText("Server or webmail URL")
            .performScrollTo()
            .performTextInput("https://work.example.org/owa/")
        ui.onNodeWithText("Connect to https://work.example.org/EWS/Exchange.asmx").assertExists()
        ui.onNodeWithText("Inbox").assertDoesNotExist()
        capture("ews")
    }

    @Test
    fun directoryUsesConnectedAccountWithoutAskingForCredentials() {
        val vm = ui.runOnIdle { ViewModelProvider(ui.activity)[Book::class.java] }
        val profile =
            CompanyAccount(
                "https://work.example.org/Microsoft-Server-ActiveSync",
                "test@example.org",
                "",
                "example",
                "14.1",
                name = "Team",
            )
        ui.runOnIdle {
            ui.activity.setContent {
                androidx.compose.material3.MaterialTheme {
                    ConnectDirectory(vm, Method.Active, emptyList(), profile, false, {})
                }
            }
        }
        ui.onNodeWithText("Team").assertExists()
        ui.onNodeWithText("Server or webmail URL").assertDoesNotExist()
        ui.onNodeWithText("Password").assertDoesNotExist()
        ui.onNodeWithText("Name, alias or email").performTextInput("Alex")
        ui.onNodeWithText("Search directory").assertIsEnabled()
        ui.onNodeWithText("Personal contacts").performClick()
        ui.onNodeWithText("Download contacts").assertIsEnabled()
    }

    @Test
    fun accountOnlyRestoreHasAReviewStep() {
        val vm = ui.runOnIdle { ViewModelProvider(ui.activity)[Book::class.java] }
        ui.waitUntil(10000) { ui.runOnIdle { !vm.accounts.loading } }
        val profile =
            CompanyAccount(
                "https://work.example.org/Microsoft-Server-ActiveSync",
                "test@example.org",
                "",
                "",
                "14.1",
                name = "Sample",
            )
        ui.runOnIdle {
            vm.restoreProfiles = listOf(profile)
            vm.review(emptyList())
        }
        ui.onNodeWithText("Sample").assertExists()
        ui.onNodeWithText("Restore 1 account").assertIsEnabled()
        ui.onNodeWithContentDescription("Back").performClick()
        ui.runOnIdle { assertTrue(vm.restoreProfiles.isEmpty()) }
    }

    @Test
    fun offlineCategorySkipsRepeatSaves() {
        val vm = ui.runOnIdle { ViewModelProvider(ui.activity)[Book::class.java] }
        val row = SpareContact(name = "Sample", email = "example@example.org")
        ui.runOnIdle { vm.saveDirectory(listOf(row, row), "Team") }
        ui.waitUntil(10000) { ui.runOnIdle { vm.people.value.size == 1 && !vm.busy } }
        ui.runOnIdle { vm.saveDirectory(listOf(row.copy(phone = "1234")), "Team") }
        ui.waitUntil(10000) { ui.runOnIdle { !vm.busy } }
        ui.runOnIdle {
            assertEquals("Team", vm.people.value.single().category)
            assertTrue(vm.people.value.single().company)
        }
        ui.onNodeWithText("Sample").assertDoesNotExist()
        ui.onNodeWithTag("tab-Mail").performClick()
        ui.onNodeWithText("Team · 1 saved").performClick()
        ui.onNodeWithText("Sample").assertExists()
        ui.onNodeWithText("Company contacts").assertExists()
        ui.onNodeWithText("Sample").performClick()
        ui.onNodeWithContentDescription("Edit").performClick()
        ui.onNodeWithText("Spare").performScrollTo().performClick()
        ui.onNodeWithText("Save").performClick()
        ui.waitUntil(10000) { ui.runOnIdle { !vm.people.value.single().company && !vm.busy } }
        ui.runOnIdle { vm.back() }
        ui.onNodeWithText("Sample").assertDoesNotExist()
        ui.onNodeWithTag("tab-People").performClick()
        ui.onNodeWithText("Sample").assertExists()
    }

    @Test
    fun dialFromDirectoryWithoutSaving() {
        val vm = ui.runOnIdle { ViewModelProvider(ui.activity)[Book::class.java] }
        val dao = ContactsDatabase.get(ui.activity).contacts()
        val before = kotlinx.coroutines.runBlocking(kotlinx.coroutines.Dispatchers.IO) { dao.all() }
        val row = SpareContact(name = "Sample", phone = "+44123456\n۵۵۵۱۲۳۴")
        ui.runOnIdle {
            ui.activity.setContent {
                androidx.compose.material3.MaterialTheme {
                    Results(vm, listOf(row), emptyList(), "Work", {}, true, {})
                }
            }
        }
        ui.onNodeWithText("Call +44123456").assertExists()
        ui.onNodeWithText("Call ۵۵۵۱۲۳۴").performScrollTo().performClick()
        ui.runOnIdle {
            val intent = org.robolectric.Shadows.shadowOf(ui.activity).nextStartedActivity
            assertEquals(android.content.Intent.ACTION_DIAL, intent.action)
            assertEquals("tel:5551234", intent.dataString)
            assertFalse(vm.busy)
        }
        assertEquals(
            before,
            kotlinx.coroutines.runBlocking(kotlinx.coroutines.Dispatchers.IO) { dao.all() },
        )
    }

    @Test
    fun fourPortraitsForBothCalendars() {
        ui.runOnIdle {
            val today = LocalDate.of(2026, 1, 17)
            val people =
                (1..4).map {
                    SpareContact(id = it.toLong(), name = "Sample $it")
                        .withBirthday(Birthday(CalendarType.GREGORIAN, 2000, 1, 16 + it))
                }
            ui.activity.settings.edit().putBoolean("portraitWidget", true).apply()
            for (calendar in CalendarType.entries) {
                val widget =
                    renderWidget(ui.activity, calendar, upcoming(people, today, calendar), 320, 80)
                        .apply(ui.activity, android.widget.FrameLayout(ui.activity))
                val row = widget.findViewById<android.widget.LinearLayout>(R.id.top)
                assertEquals(android.widget.LinearLayout.HORIZONTAL, row.orientation)
                assertEquals(4, row.childCount)
                for (i in 0 until 4) assertNotNull(
                    row.getChildAt(i).findViewById<android.widget.ImageView>(R.id.photo).drawable
                )
            }
        }
    }

    @Test
    fun phonePhotosStaySeparateAndRefresh() {
        val app = ui.activity.application
        val fake =
            ui.runOnIdle {
                org.robolectric.Robolectric.buildContentProvider(TestPhoneProvider::class.java)
                    .create(android.provider.ContactsContract.AUTHORITY)
                    .get()
            }
        fun photo(color: Int) =
            java.io
                .ByteArrayOutputStream()
                .also { out ->
                    Bitmap.createBitmap(40, 40, Bitmap.Config.ARGB_8888)
                        .apply { eraseColor(color) }
                        .compress(Bitmap.CompressFormat.PNG, 100, out)
                }
                .toByteArray()
        val vm =
            ui.runOnIdle {
                org.robolectric.Shadows.shadowOf(app)
                    .grantPermissions(android.Manifest.permission.READ_CONTACTS)

                fake.bytes = photo(android.graphics.Color.BLUE)
                ViewModelProvider(ui.activity)[Book::class.java].also { it.phone.link(true) }
            }
        assertTrue(app.phoneLinked)
        assertEquals(1, app.phoneBook().size)
        ui.waitUntil(10000) {
            ui.runOnIdle { vm.phone.people.size == 1 || vm.phone.problem != null }
        }
        assertNull(vm.phone.problem)
        val p = vm.phone.people.single()
        assertEquals(-1L, p.id)
        assertEquals("Nick", p.nickname)
        assertEquals("Author", p.job)
        assertEquals(2001, p.birthYear)
        assertEquals(android.graphics.Color.BLUE, app.avatarBitmap(p, 100)?.getPixel(10, 10))
        ui.onNodeWithText("Phone only").assertDoesNotExist()
        ui.onNodeWithTag("tab-Phone").performClick()
        ui.onNodeWithText("Phone only").performClick()
        ui.onNodeWithContentDescription("Edit").assertDoesNotExist()
        ui.onNodeWithText("Delete contact").assertDoesNotExist()
        val revision = vm.phone.revision
        ui.runOnIdle {
            fake.display = "Changed"
            fake.bytes = photo(android.graphics.Color.RED)
            app.contentResolver.notifyChange(
                android.provider.ContactsContract.Data.CONTENT_URI,
                null,
            )
        }
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
            .idleFor(500, java.util.concurrent.TimeUnit.MILLISECONDS)
        ui.waitUntil(10000) { ui.runOnIdle { vm.phone.revision > revision } }
        assertEquals(android.graphics.Color.RED, app.avatarBitmap(p, 100)?.getPixel(10, 10))
        ui.onNodeWithText("Changed").assertExists()
        ui.onNodeWithContentDescription("Back").performClick()
        ui.onNodeWithTag("tab-Dates").performClick()
        ui.onNodeWithText("Changed").assertExists()
        ui.onNodeWithTag("tab-Phone").performClick()
        ui.onNodeWithText("Disconnect").performClick()
        ui.onNodeWithText("Link phone contacts").assertExists()
        assertTrue(vm.phone.people.isEmpty())
        assertTrue(vm.people.value.isEmpty())
        assertNull(app.avatarBitmap(p, 100))
    }
}
