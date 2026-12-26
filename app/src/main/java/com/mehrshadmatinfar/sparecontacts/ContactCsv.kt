package com.mehrshadmatinfar.sparecontacts

import com.mehrshadmatinfar.sparecontacts.data.SpareContact

/** UTF-8 Google Contacts and Outlook exports with English column labels. */
object ContactCsv {
    private fun rows(text: String) = sequence {
        var quoted = false
        val field = StringBuilder()
        val cells = mutableListOf<String>()
        var i = 0
        val sep =
            if (
                text.substringBefore('\n').count { it == ';' } >
                    text.substringBefore('\n').count { it == ',' }
            )
                ';'
            else ','
        while (i < text.length) {
            val ch = text[i++]
            when {
                ch == '"' && quoted && text.getOrNull(i) == '"' -> {
                    field.append('"')
                    i++
                }
                ch == '"' -> quoted = !quoted
                !quoted && (ch == sep || ch == '\n' || ch == '\r') -> {
                    cells.add(field.toString().trim())
                    field.clear()
                    require(cells.size <= 1024)
                    if (ch != sep) {
                        if (cells.any { it.isNotEmpty() }) yield(cells.toList())
                        cells.clear()
                    }
                }
                else -> field.append(ch)
            }
        }
        require(!quoted)
        if (cells.isNotEmpty() || field.isNotEmpty()) yield(cells + field.toString().trim())
    }

    fun parse(text: String): List<SpareContact> {
        val it = rows(text).iterator()
        val header = it.next().map { label -> label.lowercase().replace("e-mail", "email") }
        val phones =
            header.indices.filter { index ->
                val key = header[index]
                key.matches(Regex("phone [0-9]+ - value")) ||
                    key in
                        listOf(
                            "phone",
                            "mobile phone",
                            "home phone",
                            "business phone",
                            "business phone 2",
                            "home phone 2",
                            "other phone",
                            "primary phone",
                        )
            }
        require(
            phones.isNotEmpty() ||
                header.any { label ->
                    label.startsWith("email") || label in listOf("name", "first name", "given name")
                }
        )
        val people = mutableListOf<SpareContact>()
        for (row in it) {
            fun col(vararg keys: String) =
                keys
                    .firstNotNullOfOrNull { key ->
                        row.getOrNull(header.indexOf(key))?.takeIf(String::isNotBlank)
                    }
                    .orEmpty()
            val numbers =
                phones
                    .flatMap { index -> row.getOrNull(index).orEmpty().split(" ::: ") }
                    .filter(String::isNotBlank)
                    .distinct()
            val email = col("email 1 - value", "email address", "email", "email 2 address")
            val name =
                col("name", "display name")
                    .ifBlank {
                        listOf(
                                col("first name", "given name"),
                                col("middle name", "additional name"),
                                col("last name", "family name"),
                            )
                            .filter(String::isNotBlank)
                            .joinToString(" ")
                    }
                    .ifBlank { col("organization name", "company") }
                    .ifBlank { numbers.firstOrNull() ?: email }
            val date = col("birthday", "birth date")
            val birthday =
                parseBirth(date)
                    ?: date
                        .split('/')
                        .takeIf { parts -> parts.size == 3 }
                        ?.let { parts -> parseBirth("${parts[2]}-${parts[0]}-${parts[1]}") }
            if (name.isNotBlank())
                people.add(
                    SpareContact(
                            name = name,
                            nickname = col("nickname", "nick name"),
                            job = col("job title", "organization title", "title", "occupation"),
                            email = email,
                            phone = numbers.joinToString("\n"),
                            category =
                                col("labels", "categories", "group membership")
                                    .substringBefore(" ::: "),
                            notes = col("notes"),
                        )
                        .withBirthday(birthday)
                        .clean()
                )
            require(people.size <= 10000)
        }
        return people
    }
}
