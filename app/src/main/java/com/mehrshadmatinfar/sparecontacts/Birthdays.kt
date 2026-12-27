package com.mehrshadmatinfar.sparecontacts

import com.mehrshadmatinfar.sparecontacts.data.SpareContact
import java.time.LocalDate
import java.time.Month
import java.time.YearMonth
import java.time.temporal.ChronoUnit

enum class CalendarType(val label: String) {
    GREGORIAN("Gregorian"),
    JALALI("Jalali");

    val other
        get() = if (this == JALALI) GREGORIAN else JALALI

    fun monthName(month: Int): String =
        if (this == GREGORIAN) Month.of(month).name.lowercase().replaceFirstChar { it.uppercase() }
        else persianMonths[month - 1]
}

private val persianMonths =
    listOf(
        "Farvardin",
        "Ordibehesht",
        "Khordad",
        "Tir",
        "Mordad",
        "Shahrivar",
        "Mehr",
        "Aban",
        "Azar",
        "Dey",
        "Bahman",
        "Esfand",
    )

// Bounded civil calendar. The leap sequence changes phase after 1498.
// Verified against Persian Calendar's calendar module, see docs/ARCHITECTURE.md.
object Solar {
    const val FIRST = 1200
    const val LAST = 1535

    fun leap(y: Int): Boolean {
        require(y in FIRST..LAST)
        val phase = if (y <= 1498) 1210 else 1503
        val slot = Math.floorMod(y - phase, 33)
        return y == 1535 || (slot <= 28 && slot % 4 == 0)
    }

    private val starts =
        LongArray(LAST - FIRST + 2).also { table ->
            val anchor = 1403 - FIRST
            table[anchor] = LocalDate.of(2024, 3, 20).toEpochDay()
            for (i in anchor until table.lastIndex) table[i + 1] =
                table[i] + if (leap(i + FIRST)) 366 else 365
            for (i in anchor - 1 downTo 0) table[i] =
                table[i + 1] - if (leap(i + FIRST)) 366 else 365
        }

    fun toCivil(year: Int, month: Int, day: Int): LocalDate {
        require(
            year in FIRST..LAST &&
                month in 1..12 &&
                day in 1..length(CalendarType.JALALI, year, month)
        )
        val days = 30 * (month - 1) + minOf(6, month - 1) + day - 1
        return LocalDate.ofEpochDay(starts[year - FIRST] + days)
    }

    fun fromCivil(date: LocalDate): Birthday {
        val epoch = date.toEpochDay()
        val result = starts.binarySearch(epoch)
        val i = if (result < 0) -result - 2 else result
        require(i in 0 until starts.lastIndex)
        val n = (epoch - starts[i]).toInt()
        val month = if (n < 186) n / 31 + 1 else (n - 186) / 30 + 7
        val day = if (n < 186) n % 31 + 1 else (n - 186) % 30 + 1
        return Birthday(CalendarType.JALALI, i + FIRST, month, day)
    }
}

fun length(type: CalendarType, year: Int?, month: Int): Int {
    require(month in 1..12)
    return when {
        type == CalendarType.GREGORIAN -> YearMonth.of(year ?: 2000, month).lengthOfMonth()
        month <= 6 -> 31
        month < 12 || year == null || Solar.leap(year) -> 30
        else -> 29
    }
}

data class Birthday(val type: CalendarType, val year: Int?, val month: Int, val day: Int) {
    init {
        require(
            year == null ||
                year in if (type == CalendarType.JALALI) Solar.FIRST..Solar.LAST else 1821..2157
        )
        require(day in 1..length(type, year, month))
    }

    fun label() = "$day ${type.monthName(month)}" + (year?.let { " $it" } ?: "")

    fun civil(y: Int = requireNotNull(year)): LocalDate {
        val d = minOf(day, length(type, y, month))
        return if (type == CalendarType.JALALI) Solar.toCivil(y, month, d)
        else LocalDate.of(y, month, d)
    }

    fun convert(to: CalendarType): Birthday? {
        if (type == to) return this
        if (year == null) return null
        return runCatching { fromDate(civil(), to) }.getOrNull()
    }

    fun next(today: LocalDate, to: CalendarType): LocalDate {
        // A missing birth year has no unique cross-calendar anniversary.
        val anchor = convert(to) ?: this
        val y = fromDate(today, anchor.type).year!!
        return anchor.civil(y).takeUnless { it < today } ?: anchor.civil(y + 1)
    }
}

fun fromDate(date: LocalDate, type: CalendarType): Birthday =
    if (type == CalendarType.JALALI) Solar.fromCivil(date)
    else Birthday(type, date.year, date.monthValue, date.dayOfMonth)

fun String.latinDigits() = map { it.digitToIntOrNull()?.digitToChar() ?: it }.joinToString("")

fun parseBirth(value: String, type: CalendarType = CalendarType.GREGORIAN): Birthday? =
    runCatching {
            val raw =
                value.trim().latinDigits().substringBefore("T").removePrefix("--").replace('/', '-')
            val parts =
                when {
                    raw.length == 8 && raw.all { it.isDigit() } ->
                        listOf(raw.take(4), raw.substring(4, 6), raw.takeLast(2))
                    raw.length == 4 && raw.all { it.isDigit() } ->
                        listOf(raw.take(2), raw.takeLast(2))
                    else -> raw.split('-')
                }.map(String::toInt)
            require(parts.size == 2 || parts.size == 3)
            val year = parts.first().takeIf { parts.size == 3 && it != 0 }
            Birthday(type, year, parts[parts.lastIndex - 1], parts.last())
        }
        .getOrNull()

val SpareContact.birthday: Birthday?
    get() =
        runCatching {
                Birthday(CalendarType.valueOf(birthCalendar), birthYear, birthMonth!!, birthDay!!)
            }
            .getOrNull()

data class Occurrence(val person: SpareContact, val date: LocalDate, val days: Long) {
    val countdown
        get() =
            when (days) {
                0L -> "Today"
                1L -> "Tomorrow"
                else -> "In $days days"
            }
}

fun upcoming(contacts: List<SpareContact>, today: LocalDate, type: CalendarType) =
    contacts
        .mapNotNull { person ->
            val date = person.birthday?.next(today, type) ?: return@mapNotNull null
            Occurrence(person, date, ChronoUnit.DAYS.between(today, date))
        }
        .sortedWith(compareBy({ it.date }, { it.person.name.lowercase() }, { it.person.id }))

internal fun Occurrence.ageLabel(type: CalendarType): String {
    val birth = person.birthday?.convert(type)?.year ?: return "Age unknown"
    val age = fromDate(date, type).year!! - birth
    return when {
        age < 0 -> "Age unknown"
        days == 0L -> "Turns $age today"
        age == 0 -> "Birth date"
        else -> "Age ${age-1} · Turns $age"
    }
}

internal fun Occurrence.monthHeading(type: CalendarType): String {
    val d = fromDate(date, type)
    return "${type.monthName(d.month)} ${d.year}"
}

// Traditional Solar Hijri animal cycle. The year changes at Nowruz.
private val solarAnimals =
    listOf(
        "Rat 🐭",
        "Ox 🐂",
        "Tiger 🐅",
        "Rabbit 🐇",
        "Dragon 🐉",
        "Snake 🐍",
        "Horse 🐎",
        "Sheep 🐑",
        "Monkey 🐒",
        "Rooster 🐓",
        "Dog 🐕",
        "Pig 🐖",
    )
private val solarSigns =
    listOf(
        "Aries ♈",
        "Taurus ♉",
        "Gemini ♊",
        "Cancer ♋",
        "Leo ♌",
        "Virgo ♍",
        "Libra ♎",
        "Scorpio ♏",
        "Sagittarius ♐",
        "Capricorn ♑",
        "Aquarius ♒",
        "Pisces ♓",
    )

fun Birthday.persianSigns(): String {
    val birth = convert(CalendarType.JALALI) ?: return "Add a birth year to show the signs"
    val month = solarSigns[birth.month - 1]
    val year = birth.year ?: return month
    return "Year of the ${solarAnimals[Math.floorMod(year-1399,12)]} · $month"
}
