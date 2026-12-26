package com.mehrshadmatinfar.sparecontacts

import com.mehrshadmatinfar.sparecontacts.data.SpareContact

private fun String.nameKey() =
    trim().lowercase().replace('ي', 'ی').replace('ك', 'ک').replace(Regex("\\s+"), " ")

private fun String.numberKey() = latinDigits().filter(Char::isDigit).removePrefix("00")

private fun SpareContact.links() = buildList {
    if (email.isNotBlank()) add("e:" + email.trim().lowercase())
    numbers.map { it.numberKey() }.filter { it.length >= 4 }.forEach { add("p:" + it) }
}

private fun sameBirthday(a: Birthday?, b: Birthday?): Boolean {
    if (a == null || b == null) return true
    val other = b.convert(a.type) ?: return false
    return a.month == other.month &&
        a.day == other.day &&
        (a.year == null || other.year == null || a.year == other.year)
}

// Collapse only in memory. Keep the provider ID of the row with the best thumbnail.
internal fun consolidatePhone(rows: List<SpareContact>, photos: Set<Long>): List<SpareContact> {
    val output = mutableListOf<SpareContact>()
    for (group in rows.groupBy { it.name.nameKey() }.values) {
        val matches = mutableListOf<SpareContact>()
        for (row in group.sortedByDescending { it.id in photos }) {
            if (
                row.numbers.isEmpty() &&
                    row.email.isBlank() &&
                    row.birthDay == null &&
                    row.id !in photos
            )
                continue
            val links = row.links()
            val index =
                matches.indexOfFirst { existing ->
                    sameBirthday(existing.birthday, row.birthday) &&
                        (links.any { it in existing.links() } ||
                            (row.birthDay != null &&
                                existing.birthDay != null &&
                                (row.phone.isBlank() || existing.phone.isBlank()) &&
                                (row.email.isBlank() ||
                                    existing.email.isBlank() ||
                                    row.email.equals(existing.email, true))))
                }
            if (index < 0) {
                matches += row
                continue
            }
            val old = matches[index]
            val merged =
                old.copy(
                    phone =
                        (old.numbers + row.numbers)
                            .distinctBy { it.numberKey() }
                            .joinToString("\n"),
                    email = old.email.ifBlank { row.email },
                    nickname = old.nickname.ifBlank { row.nickname },
                    job = old.job.ifBlank { row.job },
                )
            matches[index] =
                if (old.birthYear == null && row.birthDay != null) merged.withBirthday(row.birthday)
                else merged
        }
        output += matches
    }
    return output
}

internal fun SpareContact.saveKey() =
    when {
        email.isNotBlank() -> "email:" + email.trim().lowercase()
        else ->
            "person:" +
                name.nameKey() +
                ":" +
                numbers.map { it.numberKey() }.sorted().joinToString(",")
    }

internal fun birthdaySources(
    privateRows: List<SpareContact>,
    phone: List<SpareContact>,
): List<SpareContact> {
    val byName = phone.filter { it.birthDay != null }.groupBy { it.name.nameKey() }
    return privateRows.filterNot { p ->
        p.birthDay != null &&
            byName[p.name.nameKey()].orEmpty().any { other ->
                sameBirthday(p.birthday, other.birthday) &&
                    p.links().any { it in other.links() } &&
                    (other.birthYear != null || p.birthYear == null)
            }
    } + phone
}
