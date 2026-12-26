package com.mehrshadmatinfar.sparecontacts

import com.mehrshadmatinfar.sparecontacts.data.SpareContact
import java.time.LocalDate
import javax.crypto.AEADBadTagException
import org.junit.Assert.*
import org.junit.Test

class DomainTest {
    private val j = CalendarType.JALALI
    private val g = CalendarType.GREGORIAN
    private val contact =
        SpareContact(
                name = "آرمان, علی",
                phone = "+44123\n+99123",
                category = "Shop",
                telegram = "arman",
                instagram = "a.b",
                email = "user@example.org",
                notes = "Private",
                photo = "AQID",
                favorite = true,
            )
            .withBirthday(Birthday(j, 1379, 1, 1))

    @Test
    fun nowruzAndLeapDays() {
        assertTrue(Solar.leap(1535))
        assertFalse(Solar.leap(1499))
        assertTrue(Solar.leap(1503))
        assertEquals(LocalDate.of(2024, 3, 20), Solar.toCivil(1403, 1, 1))
        assertEquals(LocalDate.of(2025, 3, 20), Solar.toCivil(1403, 12, 30))
        assertEquals(LocalDate.of(2025, 3, 21), Solar.toCivil(1404, 1, 1))
        assertEquals(LocalDate.of(2026, 3, 21), Solar.toCivil(1405, 1, 1))
        assertNull(parseBirth("1404-12-30", j))
        assertNull(parseBirth("2025-02-29"))
        assertEquals(Birthday(j, 1403, 12, 30), parseBirth("۱۴۰۳/۱۲/۳۰", j))
    }

    @Test
    fun roundTripEveryDay() {
        for (year in Solar.FIRST..Solar.LAST) for (month in 1..12) for (day in
            1..length(j, year, month)) {
            val b = Birthday(j, year, month, day)
            assertEquals(b, Solar.fromCivil(b.civil()))
        }
    }

    @Test
    fun separateAnniversaries() {
        val b = Birthday(j, 1403, 1, 1)
        val today = LocalDate.of(2025, 3, 20)
        assertEquals(today, b.next(today, g))
        assertEquals(today.plusDays(1), b.next(today, j))
        assertEquals(today.plusDays(1), b.next(today.plusDays(1), j))
    }

    @Test
    fun leapFallbackAndUnknownYear() {
        val day = LocalDate.of(2025, 2, 28)
        val b = parseBirth("--02-29")!!
        assertEquals(day, b.next(day, j))
        assertNull(b.convert(j))
        assertEquals(LocalDate.of(2026, 2, 28), b.next(day.plusDays(1), g))
        assertEquals(
            LocalDate.of(2026, 3, 20),
            Birthday(j, 1399, 12, 30).next(day.plusMonths(2), j),
        )
    }

    @Test
    fun todayFirstAndExcludeMissing() {
        val today = LocalDate.of(2025, 12, 31)
        val list =
            listOf(
                contact.withBirthday(parseBirth("01-01")),
                SpareContact(name = "No date"),
                contact.withBirthday(parseBirth("12-31")),
            )
        assertEquals(listOf(0L, 1L), upcoming(list, today, g).map { it.days })
    }

    @Test
    fun cardsArePortable() {
        val text = Transfer.card(contact)
        assertFalse(text.contains("Private"))
        assertTrue(text.contains("BDAY:2000-03-20"))
        assertEquals(
            contact.copy(notes = "", photo = null, favorite = false),
            Transfer.parseCards(text).single(),
        )
        val long = contact.copy(name = "علی".repeat(120))
        assertEquals(long.name, Transfer.parseCards(Transfer.card(long)).single().name)
    }

    @Test
    fun backupRoundtrip() {
        val list = listOf(contact, SpareContact(name = "Cafe"))
        assertEquals(list, Transfer.read(Transfer.export(list)))
        val bytes = Transfer.export(list, "long test password")
        assertEquals(list, Transfer.read(bytes, "long test password"))
        assertThrows(AEADBadTagException::class.java) { Transfer.read(bytes, "different pass") }
        bytes[40] = (bytes[40].toInt() xor 1).toByte()
        assertThrows(AEADBadTagException::class.java) { Transfer.read(bytes, "long test password") }
    }

    @Test
    fun invalidRecordsRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            Transfer.read(
                """{"version":1,"contacts":[{"name":"X","month":2,"day":31}]}""".toByteArray()
            )
        }
    }

    @Test
    fun googleAndOutlookCsv() {
        val google =
            """First Name,Last Name,E-mail 1 - Value,Phone 1 - Value,Birthday,Notes
Sara,"Ahmadi, Jr",sara@example.com,+44123,1998-02-15,"hello, world"
"""
                .trim()
        val g = Transfer.read(google.toByteArray()).single()
        assertEquals("Sara Ahmadi, Jr", g.name)
        assertEquals("hello, world", g.notes)
        assertEquals("sara@example.com", g.email)
        assertEquals(1998, g.birthYear)
        val m =
            ContactCsv.parse(
                    "First Name;Mobile Phone;E-mail Address;Birthday\nArman;+9812;a@example.com;2/23/1990"
                )
                .single()
        assertEquals(23, m.birthDay)
        assertEquals(2, m.birthMonth)
        assertEquals("+9812", m.phone)
    }

    @Test
    fun searchAndNewFieldsRoundTrip() {
        val person =
            SpareContact(
                name = "Alex",
                nickname = "Lex",
                job = "Builder",
                phone = "+98 (912) 999-1111\n555 123",
            )
        for (q in listOf("leX", "builder", "ALEX", "۹۱۲ ۹۹۹", "(555)12", "٩١٢-٩٩٩")) assertTrue(
            person.matchesSearch(q)
        )
        assertFalse(person.matchesSearch("1111555"))
        assertEquals(person, Transfer.read(Transfer.export(listOf(person))).single())
        assertEquals(person, Transfer.parseCards(Transfer.card(person)).single())
        assertEquals(
            "Builder",
            ContactCsv.parse("Name,Nickname,Job Title\nAlex,Lex,Builder").single().job,
        )
        val old =
            Transfer.read("""{"version":1,"contacts":[{"name":"Old"}]}""".toByteArray()).single()
        assertEquals("", old.job)
    }
}
