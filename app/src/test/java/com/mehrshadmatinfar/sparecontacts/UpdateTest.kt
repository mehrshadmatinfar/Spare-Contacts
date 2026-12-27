package com.mehrshadmatinfar.sparecontacts

import com.mehrshadmatinfar.sparecontacts.data.SpareContact
import javax.crypto.KeyGenerator
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class UpdateTest {
    @Test
    fun loginRoundTrip() {
        val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        val account =
            CompanyAccount(
                "https://work.example.org/Microsoft-Server-ActiveSync",
                "test@example.org",
                "domain\\name",
                "test password",
                "14.1",
            )
        val sealed = account.seal(key)
        assertFalse(sealed.contains(account.password))
        val restored = CompanyAccount.open(key, sealed)
        assertEquals(account.endpoint, restored.endpoint)
        assertEquals(account.protocol, restored.protocol)
        assertEquals(account.login, restored.login)
        assertEquals(account.email, restored.email)
        assertEquals(account.password, restored.password)
    }

    @Test
    fun jalaliBirthSigns() {
        val b = Birthday(CalendarType.JALALI, 1404, 8, 2)
        assertEquals("Year of the Snake 🐍 · Scorpio ♏", b.persianSigns())
        assertEquals(b.persianSigns(), b.convert(CalendarType.GREGORIAN)!!.persianSigns())
        assertEquals("Scorpio ♏", b.copy(year = null).persianSigns())
        assertTrue(parseBirth("2026-03-20")!!.persianSigns().contains("Snake"))
        assertTrue(parseBirth("2026-03-21")!!.persianSigns().contains("Horse"))
        assertTrue(b.copy(year = 1387).persianSigns().contains("Rat"))
    }

    @Test
    fun companyBackupRetainsBothBooks() {
        val personal = SpareContact(name = "Sample", category = "Team")
        val work = personal.copy(company = true)
        assertNotEquals(work.identity(), personal.identity())
        val records = listOf(personal, work, work.copy(category = "Clients"))
        assertEquals(records, Transfer.read(Transfer.export(records)))
        assertEquals(3, records.distinctBy { it.identity() }.size)
    }

    @Test
    fun validEmptySyncAfterKeyKeepsPreviousPage() {
        val folder =
            node(
                0x716,
                ElementTag(0x70c, "1"),
                node(0x70e, node(0x70f, ElementTag(0x70a, "9"), ElementTag(0x708, "contacts"))),
            )
        fun page(key: String, vararg entries: ElementTag) =
            node(5, node(28, node(15, ElementTag(14, "1"), ElementTag(11, key), *entries)))
        val change = node(7, ElementTag(13, "p1"), node(29, ElementTag(0x11f, "Sample")))
        val responses =
            listOf(
                encodeTags(folder),
                encodeTags(page("1")),
                encodeTags(page("2", node(22, change), ElementTag(20))),
                byteArrayOf(),
            )
        var pos = 0
        val client =
            ActiveContacts(
                activeEndpoint("work.example.org"),
                "test@example.org",
                "test",
                "test",
                "abc",
                "14.1",
            ) { req ->
                assertEquals(if (pos == 0) "FolderSync" else "Sync", req.url.queryParameter("Cmd"))
                ContactResponse(200, null, responses[pos++])
            }
        assertEquals("Sample", runBlocking { client.contacts() }.single().name)
        assertEquals(4, pos)
    }

    @Test
    fun unexpectedResponsesStayErrorsAndAreRedacted() {
        val empty = ContactResponse(200, null, byteArrayOf())
        assertNull(empty.activePayload("Sync", true))
        assertThrows(ProviderFailure::class.java) { empty.activePayload("Search", true) }
        assertThrows(ProviderFailure::class.java) { empty.activePayload("Sync", false) }
        val html = ContactResponse(200, "text/html", "<html>private</html>".toByteArray())
        val error = assertThrows(ProviderFailure::class.java) { html.activePayload("Sync", true) }
        assertTrue(error.reason.contains("HTML"))
        assertFalse(error.reason.contains("private"))
        assertThrows(ProviderFailure::class.java) {
            ContactResponse(204, null, byteArrayOf()).activePayload("Sync", true)
        }
    }
}
