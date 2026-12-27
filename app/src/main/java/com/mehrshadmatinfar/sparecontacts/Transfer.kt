package com.mehrshadmatinfar.sparecontacts

import com.mehrshadmatinfar.sparecontacts.data.SpareContact
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import org.json.JSONArray
import org.json.JSONObject

val SpareContact.numbers
    get() = phone.lines().map(String::trim).filter(String::isNotBlank).distinct()

fun SpareContact.withBirthday(b: Birthday?) =
    copy(
        birthYear = b?.year,
        birthMonth = b?.month,
        birthDay = b?.day,
        birthCalendar = (b?.type ?: CalendarType.GREGORIAN).name,
    )

fun SpareContact.clean() =
    copy(
            name = name.trim(),
            nickname = nickname.trim(),
            job = job.trim(),
            phone = numbers.joinToString("\n"),
            email = email.trim(),
            category = category.trim().ifBlank { "Other" },
            instagram = instagram.trim().removePrefix("@"),
            telegram = telegram.trim().removePrefix("@"),
        )
        .also {
            require(
                it.name.isNotBlank() &&
                    it.name.length <= 512 &&
                    it.nickname.length <= 512 &&
                    it.job.length <= 512 &&
                    it.phone.length <= 4096 &&
                    it.email.length <= 2048 &&
                    it.category.length <= 256 &&
                    it.notes.length <= 32000 &&
                    it.instagram.length <= 128 &&
                    it.telegram.length <= 128 &&
                    (it.photo?.length ?: 0) <= 200000
            )
        }

fun SpareContact.identity() =
    listOf(
        company.toString(),
        if (company) category.lowercase().trim() else "",
        name.lowercase().trim(),
        numbers.map { n -> n.latinDigits().filter(Char::isDigit) }.sorted().joinToString(","),
        email.lowercase().trim(),
    )

internal class BackupContents(
    val contacts: List<SpareContact>,
    val profiles: List<CompanyAccount> = emptyList(),
)

object Transfer {
    const val MAX = 16 * 1024 * 1024
    private val magic = "SPARE01".toByteArray()

    private fun cipher(password: String, salt: ByteArray, iv: ByteArray, mode: Int): Cipher {
        val spec = PBEKeySpec(password.toCharArray(), salt, 600_000, 256)
        val key =
            try {
                SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
            } finally {
                spec.clearPassword()
            }
        return Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
            key.fill(0)
            updateAAD(magic)
        }
    }

    fun export(contacts: List<SpareContact>, password: String = ""): ByteArray =
        backup(contacts, password, emptyList(), false)

    internal fun backup(
        contacts: List<SpareContact>,
        password: String,
        profiles: List<CompanyAccount>,
        includePasswords: Boolean = false,
    ): ByteArray {
        require(profiles.isEmpty() || password.length >= 8)
        require(!includePasswords || password.length >= 8)
        require(profiles.size <= 100 && contacts.size <= 10000)
        require(contacts.isNotEmpty() || profiles.isNotEmpty())
        val list = JSONArray()
        var total = 0
        contacts.forEach { c ->
            val obj =
                JSONObject()
                    .put("name", c.name)
                    .put("nickname", c.nickname)
                    .put("job", c.job)
                    .put("phone", c.phone)
                    .put("email", c.email)
                    .put("company", c.company)
                    .put("category", c.category)
                    .put("notes", c.notes)
                    .put("telegram", c.telegram)
                    .put("instagram", c.instagram)
                    .put("favorite", c.favorite)
                    .put("photo", c.photo)
                    .put("calendar", c.birthCalendar)
                    .put("year", c.birthYear)
                    .put("month", c.birthMonth)
                    .put("day", c.birthDay)
            total += obj.toString().toByteArray().size + 1
            require(total < MAX - 256)
            list.put(obj)
        }
        val root = JSONObject().put("version", 1).put("contacts", list)
        if (profiles.isNotEmpty()) {
            val settings = JSONArray()
            profiles.forEach { a ->
                val value = a.json(includePasswords)
                total += value.toString().toByteArray().size + 1
                require(total < MAX - 256)
                settings.put(value)
            }
            root.put("accounts", settings)
        }
        val bytes = root.toString().toByteArray()
        require(bytes.size <= MAX - 51)
        if (password.isEmpty()) return bytes
        require(password.length >= 8)
        val random = SecureRandom()
        val salt = ByteArray(16).also(random::nextBytes)
        val iv = ByteArray(12).also(random::nextBytes)
        return magic + salt + iv + cipher(password, salt, iv, Cipher.ENCRYPT_MODE).doFinal(bytes)
    }

    fun read(bytes: ByteArray, password: String = ""): List<SpareContact> =
        restore(bytes, password).contacts

    internal fun restore(bytes: ByteArray, password: String = ""): BackupContents {
        require(bytes.size in 1..MAX)
        val encrypted = bytes.take(magic.size) == magic.toList()
        val payload =
            if (encrypted) {
                require(password.isNotEmpty() && bytes.size > 51)
                cipher(
                        password,
                        bytes.copyOfRange(7, 23),
                        bytes.copyOfRange(23, 35),
                        Cipher.DECRYPT_MODE,
                    )
                    .doFinal(bytes, 35, bytes.size - 35)
            } else bytes
        val text = payload.decodeToString().removePrefix("\uFEFF").trim()
        if (text.startsWith("BEGIN:VCARD", true)) return BackupContents(parseCards(text))
        if (!encrypted && !text.startsWith("{")) return BackupContents(ContactCsv.parse(text))
        val root = JSONObject(text)
        require(root.getInt("version") == 1)
        val array = root.getJSONArray("contacts")
        val accounts = if (encrypted) root.optJSONArray("accounts") else null
        val count = accounts?.length() ?: 0
        require(count <= 100 && array.length() <= 10000 && (count > 0 || array.length() > 0))
        val profiles =
            List(count) {
                CompanyAccount.parse(requireNotNull(accounts).getJSONObject(it), restoring = true)
            }
        val contacts =
            List(array.length()) { i ->
                val o = array.getJSONObject(i)
                fun num(key: String) = if (o.isNull(key)) null else o.getInt(key)
                val person =
                    SpareContact(
                            name = o.getString("name"),
                            nickname = o.optString("nickname"),
                            job = o.optString("job"),
                            phone = o.optString("phone"),
                            email = o.optString("email"),
                            company = o.optBoolean("company"),
                            category = o.optString("category"),
                            notes = o.optString("notes"),
                            instagram = o.optString("instagram"),
                            telegram = o.optString("telegram"),
                            favorite = o.optBoolean("favorite"),
                            photo = o.optString("photo").ifBlank { null },
                            birthCalendar = o.optString("calendar", "GREGORIAN"),
                            birthYear = num("year"),
                            birthMonth = num("month"),
                            birthDay = num("day"),
                        )
                        .clean()
                require(
                    listOf(person.birthYear, person.birthMonth, person.birthDay).all {
                        it == null
                    } || person.birthday != null
                )
                person.photo?.let { Base64.getDecoder().decode(it) }
                person
            }
        return BackupContents(contacts, profiles)
    }

    private fun escape(s: String) =
        s.replace("\\", "\\\\")
            .replace("\r", "")
            .replace("\n", "\\n")
            .replace(",", "\\,")
            .replace(";", "\\;")

    private fun unescape(s: String) =
        Regex("""\\(.)""").replace(s) {
            if (it.groupValues[1].equals("n", true)) "\n" else it.groupValues[1]
        }

    private fun Birthday.iso() =
        (year?.let { "$it-" } ?: "--") +
            month.toString().padStart(2, '0') +
            "-" +
            day.toString().padStart(2, '0')

    fun card(c: SpareContact) = buildString {
        fun field(key: String, value: String) {
            if (value.isBlank()) return
            var width = 0
            (key + ":" + value).codePoints().forEach { point ->
                val str = String(Character.toChars(point))
                val size = str.toByteArray().size
                if (width + size > 75) {
                    append("\r\n ")
                    width = 1
                }
                append(str)
                width += size
            }
            append("\r\n")
        }
        field("BEGIN", "VCARD")
        field("VERSION", "3.0")
        field("FN", escape(c.name))
        field("NICKNAME", escape(c.nickname))
        field("TITLE", escape(c.job))
        field("N", escape(c.name) + ";;;;")
        c.numbers.forEach { field("TEL", escape(it)) }
        field("EMAIL", escape(c.email))
        field("CATEGORIES", escape(c.category))
        field("X-TELEGRAM", escape(c.telegram))
        field("X-INSTAGRAM", escape(c.instagram))
        c.birthday?.let { b ->
            b.convert(CalendarType.GREGORIAN)?.let { field("BDAY", it.iso()) }
            if (b.type == CalendarType.JALALI) field("X-JALALI-BDAY", b.iso())
        }
        field("END", "VCARD")
    }

    fun parseCards(input: String): List<SpareContact> {
        val result = mutableListOf<SpareContact>()
        val fields = mutableMapOf<String, MutableList<String>>()
        fun value(k: String) = fields[k]?.firstOrNull().orEmpty()
        for (line in input.replace(Regex("\\r?\\n[ \\t]"), "").lineSequence()) {
            if (':' !in line) continue
            val key =
                line.substringBefore(':').substringBefore(';').substringAfterLast('.').uppercase()
            val v = unescape(line.substringAfter(':').trim())
            when (key) {
                "BEGIN" -> fields.clear()
                "END" ->
                    if (v.equals("VCARD", true)) {
                        val phones =
                            fields["TEL"].orEmpty().map { it.removePrefix("tel:") }.distinct()
                        val name =
                            value("FN")
                                .ifBlank {
                                    value("N").split(';').reversed().joinToString(" ").trim()
                                }
                                .ifBlank { phones.firstOrNull().orEmpty() }
                                .ifBlank { value("EMAIL") }
                        val b =
                            parseBirth(value("X-JALALI-BDAY"), CalendarType.JALALI)
                                ?: parseBirth(value("BDAY"))
                        if (name.isNotBlank())
                            result +=
                                SpareContact(
                                        name = name,
                                        nickname = value("NICKNAME"),
                                        job = value("TITLE"),
                                        phone = phones.joinToString("\n"),
                                        email = value("EMAIL"),
                                        category = value("CATEGORIES"),
                                        notes = value("NOTE"),
                                        telegram = value("X-TELEGRAM"),
                                        instagram = value("X-INSTAGRAM"),
                                    )
                                    .withBirthday(b)
                                    .clean()
                        require(result.size <= 10000)
                        fields.clear()
                    }
                "N",
                "FN",
                "NICKNAME",
                "TITLE",
                "TEL",
                "EMAIL",
                "CATEGORIES",
                "NOTE",
                "X-TELEGRAM",
                "X-INSTAGRAM",
                "X-JALALI-BDAY",
                "BDAY" -> fields.getOrPut(key) { mutableListOf() }.add(v)
            }
        }
        return result
    }
}

/** Normalize only the phone query. Never join digits across two distinct numbers. */
fun SpareContact.matchesSearch(query: String): Boolean {
    val q = query.trim().latinDigits()
    if (q.isBlank()) return true
    if (
        listOf(name, nickname, job, email, category, telegram, instagram, notes).any {
            it.contains(q, true)
        }
    )
        return true
    if (q.any { !it.isDigit() && it !in "+()-. " }) return false
    val digits = q.filter(Char::isDigit)
    return digits.isNotEmpty() &&
        numbers.any { it.latinDigits().filter(Char::isDigit).contains(digits) }
}
