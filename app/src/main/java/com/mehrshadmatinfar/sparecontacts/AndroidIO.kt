package com.mehrshadmatinfar.sparecontacts

import android.content.Context
import android.content.Intent
import android.graphics.*
import android.media.ExifInterface
import android.net.Uri
import android.provider.ContactsContract.CommonDataKinds.*
import android.provider.ContactsContract.Data
import android.widget.Toast
import androidx.core.content.FileProvider
import com.mehrshadmatinfar.sparecontacts.data.SpareContact
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.util.Base64
import java.util.UUID

fun Context.toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()

fun Context.open(uri: String, action: String = Intent.ACTION_VIEW) {
    try {
        startActivity(Intent(action, Uri.parse(uri)))
    } catch (_: Exception) {
        toast("No compatible app is available.")
    }
}

fun Context.dial(number: String) =
    open("tel:" + Uri.encode(number.latinDigits()), Intent.ACTION_DIAL)

fun Context.sms(number: String) =
    open("smsto:" + Uri.encode(number.latinDigits()), Intent.ACTION_SENDTO)

fun Context.social(number: String, whatsapp: Boolean) {
    val clean =
        number.latinDigits().filter { it.isDigit() || it == '+' }.replaceFirst(Regex("^00"), "+")
    if (!clean.matches(Regex("\\+[1-9][0-9]{5,14}")))
        return toast("Include a country code, for example +98.")
    open(if (whatsapp) "https://wa.me/" + clean.drop(1) else "https://t.me/$clean")
}

fun Context.shareText(text: String) {
    startActivity(
        Intent.createChooser(
            Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text),
            "Share",
        )
    )
}

fun Context.shareFile(bytes: ByteArray, json: Boolean) {
    val dir = File(cacheDir, "share").apply { mkdirs() }
    dir.listFiles()
        ?.filter { it.lastModified() < System.currentTimeMillis() - 86400000 }
        ?.forEach { it.delete() }
    val ext = if (json) "json" else "vcf"
    val file = File(dir, "contact-${UUID.randomUUID()}.$ext").apply { writeBytes(bytes) }
    val uri = FileProvider.getUriForFile(this, "$packageName.files", file)
    val send =
        Intent(Intent.ACTION_SEND)
            .setType(if (json) "application/json" else "text/x-vcard")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    startActivity(Intent.createChooser(send, "Share contact"))
}

fun InputStream.limited(): ByteArray = use { stream ->
    val buffer = ByteArray(8192)
    val out = ByteArrayOutputStream()
    while (true) {
        val read = stream.read(buffer)
        if (read < 0) break
        require(out.size() + read <= Transfer.MAX)
        out.write(buffer, 0, read)
    }
    out.toByteArray()
}

private fun scaled(bytes: ByteArray, target: Int): Bitmap {
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
    require(options.outWidth in 1..32768 && options.outHeight in 1..32768)
    while (
        maxOf(options.outWidth, options.outHeight) / options.inSampleSize.coerceAtLeast(1) >
            2 * target
    ) options.inSampleSize = options.inSampleSize.coerceAtLeast(1) * 2
    options.inJustDecodeBounds = false
    return requireNotNull(BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options))
}

fun Context.photo(uri: Uri): String {
    val bytes = requireNotNull(contentResolver.openInputStream(uri)).limited()
    val source = scaled(bytes, 320)
    val orientation =
        runCatching {
                ExifInterface(bytes.inputStream()).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)
            }
            .getOrDefault(1)
    val rotation =
        Matrix().apply {
            when (orientation) {
                2 -> setScale(-1f, 1f)
                3 -> setRotate(180f)
                4 -> setScale(1f, -1f)
                5 -> {
                    setRotate(90f)
                    postScale(-1f, 1f)
                }
                6 -> setRotate(90f)
                7 -> {
                    setRotate(-90f)
                    postScale(-1f, 1f)
                }
                8 -> setRotate(-90f)
            }
        }
    val side = minOf(source.width, source.height)
    val square =
        Bitmap.createBitmap(
            source,
            (source.width - side) / 2,
            (source.height - side) / 2,
            side,
            side,
            rotation,
            true,
        )
    val out = ByteArrayOutputStream()
    Bitmap.createScaledBitmap(square, 320, 320, true).compress(Bitmap.CompressFormat.JPEG, 85, out)
    return Base64.getEncoder().encodeToString(out.toByteArray())
}

fun SpareContact.picture(size: Int = 128): Bitmap? =
    photo?.let { runCatching { scaled(Base64.getDecoder().decode(it), size) }.getOrNull() }

fun SpareContact.initials() =
    name.trim().split(Regex("\\s+")).take(2).joinToString("") { it.take(1) }.uppercase()

fun Context.avatarBitmap(person: SpareContact, size: Int): Bitmap? {
    if (person.id >= 0) return person.picture(size)
    if (!phoneLinked) return null
    val uri =
        android.content.ContentUris.withAppendedId(
            android.provider.ContactsContract.Contacts.CONTENT_URI,
            -person.id,
        )
    return runCatching {
            android.provider.ContactsContract.Contacts.openContactPhotoInputStream(
                    contentResolver,
                    uri,
                    false,
                )
                ?.let { scaled(it.limited(), size) }
        }
        .getOrNull()
}

fun SpareContact.roundIcon(
    context: Context,
    highlight: Boolean = false,
    smile: Boolean = false,
): Bitmap {
    val result = Bitmap.createBitmap(108, 108, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(result)
    val paint =
        Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            color = if (highlight) 0xff155cc1.toInt() else 0xffd7e6ff.toInt()
        }
    canvas.drawCircle(54f, 54f, 53f, paint)
    val image = context.avatarBitmap(this, 108)
    if (image == null && smile) {
        // A high-contrast face remains legible even in a short birthday row.
        val palette =
            intArrayOf(
                0xff9edbff.toInt(),
                0xff9ce4d0.toInt(),
                0xffffc1a8.toInt(),
                0xffd0c5ff.toInt(),
            )
        paint.color =
            if (highlight) 0xffffce54.toInt()
            else palette[Math.floorMod(name.hashCode(), palette.size)]
        canvas.drawCircle(54f, 54f, if (highlight) 47f else 53f, paint)
        paint.color = 0xff20294a.toInt()
        for (x in listOf(36f, 72f)) canvas.drawOval(x - 5, 34f, x + 5, 49f, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 7f
        paint.strokeCap = Paint.Cap.ROUND
        canvas.drawArc(31f, 35f, 77f, 78f, 20f, 140f, false, paint)
    } else if (image == null) {
        paint.color = if (highlight) Color.WHITE else 0xff164c96.toInt()
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = 40f
        canvas.drawText(initials(), 54f, 54f - (paint.descent() + paint.ascent()) / 2, paint)
    } else {
        paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        canvas.drawBitmap(image, null, Rect(0, 0, 108, 108), paint)
    }
    return result
}

fun Context.phoneBook(): List<SpareContact> {
    val photos = mutableSetOf<Long>()
    val map = linkedMapOf<Long, SpareContact>()
    val fields =
        arrayOf(
            Data.CONTACT_ID,
            Data.DISPLAY_NAME_PRIMARY,
            Data.MIMETYPE,
            Data.DATA1,
            Data.DATA2,
            Data.DATA4,
            Data.PHOTO_ID,
        )
    val types =
        arrayOf(
            Phone.CONTENT_ITEM_TYPE,
            Event.CONTENT_ITEM_TYPE,
            Email.CONTENT_ITEM_TYPE,
            Nickname.CONTENT_ITEM_TYPE,
            Organization.CONTENT_ITEM_TYPE,
            StructuredName.CONTENT_ITEM_TYPE,
        )
    requireNotNull(
            contentResolver.query(
                Data.CONTENT_URI,
                fields,
                "${Data.MIMETYPE} IN (?,?,?,?,?,?)",
                types,
                "${Data.DISPLAY_NAME_PRIMARY} COLLATE LOCALIZED ASC",
            )
        )
        .use { cursor ->
            while (cursor.moveToNext()) {
                val id = -cursor.getLong(0)
                if (!cursor.isNull(6) && cursor.getLong(6) > 0) photos.add(id)
                val value = cursor.getString(3).orEmpty()
                val old =
                    map.getOrPut(id) {
                        SpareContact(
                            id = id,
                            name = cursor.getString(1) ?: value,
                            category = "Phone contact",
                        )
                    }
                when (cursor.getString(2)) {
                    Nickname.CONTENT_ITEM_TYPE -> map[id] = old.copy(nickname = value)
                    Organization.CONTENT_ITEM_TYPE ->
                        map[id] =
                            old.copy(job = cursor.getString(5)?.takeIf { it.isNotBlank() } ?: value)
                    Phone.CONTENT_ITEM_TYPE ->
                        map[id] =
                            old.copy(phone = (old.numbers + value).distinct().joinToString("\n"))
                    Email.CONTENT_ITEM_TYPE ->
                        if (old.email.isBlank()) map[id] = old.copy(email = value)
                    Event.CONTENT_ITEM_TYPE ->
                        if (cursor.getInt(4) == Event.TYPE_BIRTHDAY) {
                            parseBirth(value)?.let { map[id] = old.withBirthday(it) }
                        }
                }
            }
        }
    return consolidatePhone(
        map.values.mapNotNull { runCatching { it.clean() }.getOrNull() },
        photos,
    )
}
