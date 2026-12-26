package com.mehrshadmatinfar.sparecontacts

import androidx.room.Room
import com.mehrshadmatinfar.sparecontacts.data.*
import java.io.IOException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class IntegrationTest {
    @Test
    fun upgradePreservesExistingContacts() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val name = "v2-test.db"
        context.openOrCreateDatabase(name, 0, null).use { db ->
            db.execSQL(
                """CREATE TABLE spare_contacts (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
 name TEXT NOT NULL, phone TEXT NOT NULL, category TEXT NOT NULL, notes TEXT NOT NULL,
 instagram TEXT NOT NULL, telegram TEXT NOT NULL, photoUri TEXT, email TEXT NOT NULL DEFAULT '',
 birthYear INTEGER, birthMonth INTEGER, birthDay INTEGER, birthCalendar TEXT NOT NULL, favorite INTEGER NOT NULL)"""
            )
            db.execSQL(
                """INSERT INTO spare_contacts (name,phone,category,notes,instagram,telegram,birthCalendar,favorite,birthMonth,birthDay)
 VALUES ('Old contact','1234','Work','old notes','','','GREGORIAN',1,2,28)"""
            )
            db.version = 2
        }
        val room =
            Room.databaseBuilder(context, ContactsDatabase::class.java, name)
                .addMigrations(ContactsDatabase.fieldsMigration, ContactsDatabase.companyMigration)
                .build()
        try {
            val item = room.contacts().all().single()
            assertEquals("Old contact", item.name)
            assertFalse(item.company)
            assertEquals("old notes", item.notes)
            assertEquals(28, item.birthDay)
            assertEquals("", item.job)
            assertEquals("", item.nickname)
            room.contacts().upsert(item.copy(job = "Editor", nickname = "Nick", company = true))
            assertEquals("Nick", room.contacts().all().single().nickname)
            assertTrue(room.contacts().all().single().company)
        } finally {
            room.close()
            context.deleteDatabase(name)
        }
    }

    @Test
    fun owaIsOnlyAnEndpointHint() {
        for (url in
            listOf(
                "https://work.example/owa/auth/logon.aspx",
                "https://work.example/owa/#path=/people",
                "work.example",
                "https://work.example/EWS/Exchange.asmx?token=unused",
            )) assertEquals(
            "https://work.example/EWS/Exchange.asmx",
            exchangeEndpoint(url).toString(),
        )
        for (url in
            listOf(
                "http://work.example",
                "https://work.example@external.example",
                "https://work.example/not-a-service",
                "https://a:b@server/owa/",
                "",
            )) assertThrows(IllegalArgumentException::class.java) { exchangeEndpoint(url) }
    }

    private fun response(body: String, code: String = "NoError") =
        exchangeResponse(
            """<s:Envelope xmlns:s="urn:s" xmlns:m="urn:m" xmlns:t="urn:t"><s:Body><m:ResponseCode>$code</m:ResponseCode>$body</s:Body></s:Envelope>"""
        )

    @Test
    fun organizationDirectoryAndPersonalContacts() {
        val item =
            """<t:Contact><t:DisplayName>Alex Smith</t:DisplayName><t:EmailAddresses><t:Entry Key="EmailAddress1">SMTP:alex@example.org</t:Entry></t:EmailAddresses>
 <t:PhoneNumbers><t:Entry Key="BusinessPhone">444</t:Entry><t:Entry Key="MobilePhone">555</t:Entry></t:PhoneNumbers>
 <t:JobTitle>Engineer</t:JobTitle><t:Birthday>2000-01-02T00:00:00Z</t:Birthday></t:Contact>"""
        val people =
            exchangePeople(
                response(
                    """<t:Resolution><t:Mailbox><t:EmailAddress>alex@example.org</t:EmailAddress></t:Mailbox>$item</t:Resolution>
 <t:Resolution><t:Mailbox><t:Name>Alex Doe</t:Name><t:EmailAddress>doe@example.org</t:EmailAddress></t:Mailbox></t:Resolution>""",
                    "ErrorNameResolutionMultipleResults",
                )
            )
        assertEquals(2, people.size)
        assertEquals("Alex Doe", people.last().name)
        val contact = exchangePeople(response(item)).single()
        assertEquals(people.first(), contact)
        assertEquals("alex@example.org", contact.email)
        assertEquals("Engineer", contact.job)
        assertEquals(listOf("555", "444"), contact.numbers)
        assertEquals(2000, contact.birthYear)
        assertTrue(exchangePeople(response("", "ErrorNameResolutionNoResults")).isEmpty())
    }

    @Test
    fun exchangeRejectsWebFormsAndLogData() {
        assertThrows(ProviderFailure::class.java) {
            exchangeResponse("<html><body>Login</body></html>")
        }
        assertThrows(ProviderFailure::class.java) { exchangeResponse("<!DOCTYPE a><a/>") }
        assertThrows(ProviderFailure::class.java) { response("", "ErrorAccessDenied") }
        val context = RuntimeEnvironment.getApplication()
        for (e in
            listOf(
                IOException("private@example.org"),
                IllegalStateException("private@example.org"),
            )) context.record("Test", diagnostic(e))
        assertFalse(context.settings.getString("log", "")!!.contains("private"))
    }

    @Test
    fun androidLookupRespectsProviderSettings() {
        val context = RuntimeEnvironment.getApplication()
        org.robolectric.Robolectric.buildContentProvider(TestPhoneProvider::class.java)
            .create(android.provider.ContactsContract.AUTHORITY)
        val sources = context.accountSources()
        assertEquals(2, sources.size)
        assertFalse(sources.first().export)
        assertTrue(sources.last().export)
        assertThrows(ProviderFailure::class.java) {
            context.lookup(sources.first().copy(export = true), "Sam", 0)
        }
        assertEquals("sample@example.org", context.lookup(sources.last(), "Sam", 0).single().email)
    }
}
