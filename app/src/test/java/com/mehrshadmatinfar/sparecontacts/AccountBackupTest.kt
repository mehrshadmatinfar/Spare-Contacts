package com.mehrshadmatinfar.sparecontacts

import com.mehrshadmatinfar.sparecontacts.data.SpareContact
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class AccountBackupTest {
    private val server = "https://work.example.org/Microsoft-Server-ActiveSync"
    private val user =
        CompanyAccount(
            server,
            "test@example.org",
            "test",
            "example",
            "14.1",
            name = "Work",
            icon = 4,
            photo = "aWNvbg==",
        )
    private val contacts = listOf(SpareContact(name = "Private"))
    private val password = "sample backup phrase"

    @Test
    fun profileBackupDefaultsToNoPassword() {
        val restored = Transfer.restore(Transfer.backup(contacts, password, listOf(user)), password)
        assertEquals(contacts, restored.contacts)
        val profile = restored.profiles.single()
        assertEquals("Work", profile.name)
        assertEquals(4, profile.icon)
        assertEquals(user.photo, profile.photo)
        assertEquals(user.identity, profile.identity)
        assertNotEquals(user.id, profile.id)
        assertEquals("", profile.password)
    }

    @Test
    fun multipleAccountsSameProviderWithoutContacts() {
        val other =
            CompanyAccount(
                server,
                "other@example.org",
                "other",
                "different",
                "12.1",
                name = "Second",
            )
        val data = Transfer.backup(emptyList(), password, listOf(user, other), true)
        val profiles = Transfer.restore(data, password).profiles
        assertEquals(listOf(user.identity, other.identity), profiles.map { it.identity })
        assertEquals(listOf("example", "different"), profiles.map { it.password })
        assertEquals(listOf("14.1", "12.1"), profiles.map { it.protocol })
    }

    @Test
    fun plainContactFilesNeverCarryAccountSettings() {
        assertThrows(IllegalArgumentException::class.java) {
            Transfer.backup(contacts, "", listOf(user))
        }
        val obj = JSONObject(Transfer.export(contacts).decodeToString())
        assertFalse(obj.has("accounts"))
        obj.put("accounts", org.json.JSONArray().put(user.json(true)))
        assertTrue(Transfer.restore(obj.toString().toByteArray()).profiles.isEmpty())
    }

    @Test
    fun olderLocalLoginKeepsWorking() {
        val legacy =
            JSONObject()
                .put("endpoint", server)
                .put("email", user.email)
                .put("login", user.login)
                .put("protocol", user.protocol)
                .put("password", user.password)
        val profile = CompanyAccount.parse(legacy, "Active")
        assertEquals(Method.Active, profile.method)
        assertEquals("Active", profile.id)
        assertEquals(user.identity, profile.identity)
        assertEquals(user.email, profile.title)
    }

    @Test
    fun deviceRequiresRelinkingAndGraphOmitsSecrets() {
        val graph =
            CompanyAccount("client-id", "", "", "ignored", "", Method.Graph, name = "Microsoft")
        val device = CompanyAccount("101", "", "Android", "ignored", "", Method.Device)
        val profiles =
            Transfer.restore(
                    Transfer.backup(contacts, password, listOf(device, graph), true),
                    password,
                )
                .profiles
        assertTrue(profiles.all { it.password.isEmpty() })
        assertEquals("", profiles.first().endpoint)
        assertEquals("client-id", profiles.last().endpoint)
    }

    @Test
    fun rejectInvalidConnectionProfiles() {
        val data = user.json(true)
        data.put("endpoint", "http://invalid.example.org")
        assertThrows(IllegalArgumentException::class.java) { CompanyAccount.parse(data) }
        val dav = CompanyAccount("https://me:secret@work.example.org", "", "", "", "", Method.Dav)
        assertThrows(IllegalArgumentException::class.java) { CompanyAccount.parse(dav.json(false)) }
    }
}
