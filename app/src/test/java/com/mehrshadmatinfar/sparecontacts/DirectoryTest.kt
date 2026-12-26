package com.mehrshadmatinfar.sparecontacts

import com.mehrshadmatinfar.sparecontacts.data.SpareContact
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class DirectoryTest {
    @Test
    fun activeSearchWireFormat() {
        val bytes = encodeTags(galRequest("Sam"))
        assertEquals(
            "03016a00000f4547480347414c0001490353616d00014a4b03302d39390001010101",
            bytes.joinToString("") { "%02x".format(it) },
        )
        assertEquals(galRequest("سارا"), decodeTags(encodeTags(galRequest("سارا"))))
        assertThrows(IllegalArgumentException::class.java) {
            decodeTags(bytes.dropLast(1).toByteArray())
        }
        assertThrows(IllegalArgumentException::class.java) { galRequest("") }
    }

    @Test
    fun activeSearchResponse() {
        val status = ElementTag(0xf0c, "1")
        val entry =
            node(
                0xf0e,
                node(
                    0xf0f,
                    ElementTag(0x1005, "Sam"),
                    ElementTag(0x100e, "5555"),
                    ElementTag(0x100f, "sample@example.org"),
                    ElementTag(0x1008, "Editor"),
                ),
            )
        val result =
            node(
                0xf05,
                status,
                node(0xf0d, node(0xf07, status, entry, entry, ElementTag(0xf10, "2"))),
            )
        val people = galResults(decodeTags(encodeTags(result)))
        assertEquals(2, people.size)
        assertEquals("5555", people.first().phone)
        assertEquals("Editor", people.last().job)
        assertThrows(ProviderFailure::class.java) {
            galResults(node(0xf05, ElementTag(0xf0c, "142")))
        }
    }

    @Test
    fun activeContactsConversion() {
        val result =
            activeContact(
                node(
                    29,
                    ElementTag(0x11f, "Ali"),
                    ElementTag(0x129, "Test"),
                    ElementTag(0x11b, "Ali <a@example.org>"),
                    ElementTag(0x108, "1990-02-01T00:00:00.000Z"),
                    ElementTag(0x12b, "5555"),
                )
            )!!
        assertEquals("Ali Test", result.name)
        assertEquals("a@example.org", result.email)
        assertEquals(1990, result.birthYear)
        assertEquals("5555", result.phone)
        assertEquals(
            "https://work.example/Microsoft-Server-ActiveSync",
            activeEndpoint("https://work.example/owa/#path=/people").toString(),
        )
        assertThrows(IllegalArgumentException::class.java) { activeEndpoint("http://work.example") }
    }

    @Test
    fun bestPhoneRowKeepsPhotoAndBirthday() {
        val one =
            SpareContact(-1, "Sam", phone = "+98 912-1234").withBirthday(parseBirth("1990-01-03"))
        val two = SpareContact(-2, "Sam", phone = "00989121234", job = "Writer")
        val empty = SpareContact(-3, "Sam")
        val other = one.copy(id = -4, phone = "7778888")
        val rows = consolidatePhone(listOf(one, two, empty, other), setOf(-2L))
        assertEquals(2, rows.size)
        val best = rows.first()
        assertEquals(-2L, best.id)
        assertEquals("Writer", best.job)
        assertEquals(1990, best.birthYear)
        assertEquals(1, best.numbers.size)
        assertEquals(2, birthdaySources(listOf(one.copy(id = 8)), rows).size)
        assertEquals(
            2,
            consolidatePhone(listOf(one, two.withBirthday(parseBirth("1993-05-07"))), emptySet())
                .size,
        )
    }

    @Test
    fun birthdayAgesAndMonthBoundaries() {
        val miladi = CalendarType.GREGORIAN
        val people =
            listOf("2000-12-31", "2002-01-01", "--01-03").map {
                SpareContact(name = "Sample").withBirthday(parseBirth(it))
            }
        val list = upcoming(people, LocalDate.of(2026, 12, 31), miladi)
        assertEquals(
            listOf("December 2026", "January 2027"),
            list.map { it.monthHeading(miladi) }.distinct(),
        )
        assertEquals(
            listOf("Turns 26 today", "Age 24 · Turns 25", "Age unknown"),
            list.map { it.ageLabel(miladi) },
        )
        val jalali = CalendarType.JALALI
        val row = SpareContact(name = "Sample").withBirthday(Birthday(jalali, 1380, 1, 1))
        val event = upcoming(listOf(row), Birthday(jalali, 1405, 1, 1).civil(), jalali).single()
        assertEquals("Farvardin 1405", event.monthHeading(jalali))
        assertEquals("Turns 25 today", event.ageLabel(jalali))
    }
}
