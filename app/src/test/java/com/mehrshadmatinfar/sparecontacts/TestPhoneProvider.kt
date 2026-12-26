package com.mehrshadmatinfar.sparecontacts

import android.content.ContentProvider
import android.content.ContentValues
import android.database.MatrixCursor
import android.net.Uri
import android.provider.ContactsContract.CommonDataKinds.*
import android.provider.ContactsContract.Data

class TestPhoneProvider : ContentProvider() {
    var display = "Phone only"
    var bytes = byteArrayOf()

    override fun onCreate() = true

    override fun getType(uri: Uri): String? = null

    override fun delete(uri: Uri, selection: String?, args: Array<out String>?): Int =
        error("Unexpected delete")

    override fun insert(uri: Uri, values: ContentValues?): Uri = error("Unexpected insert")

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        args: Array<out String>?,
    ): Int = error("Unexpected update")

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        args: Array<out String>?,
        sortOrder: String?,
    ): MatrixCursor {
        if (uri.lastPathSegment == "photo")
            return MatrixCursor(arrayOf(Photo.PHOTO)).apply { addRow(arrayOf<Any>(bytes)) }
        if (uri == android.provider.ContactsContract.Directory.CONTENT_URI)
            return MatrixCursor(requireNotNull(projection)).apply {
                addRow(arrayOf<Any?>(0, "Local", null, 0))
                addRow(
                    arrayOf<Any?>(
                        3,
                        "Example",
                        null,
                        android.provider.ContactsContract.Directory.EXPORT_SUPPORT_NONE,
                    )
                )
                addRow(
                    arrayOf<Any?>(
                        4,
                        "Team",
                        null,
                        android.provider.ContactsContract.Directory.EXPORT_SUPPORT_ANY_ACCOUNT,
                    )
                )
            }
        if (uri.getQueryParameter("directory") == "4")
            return MatrixCursor(requireNotNull(projection)).apply {
                addRow(arrayOf<Any?>("Sample", "sample@example.org"))
            }
        check(uri == Data.CONTENT_URI)
        return MatrixCursor(requireNotNull(projection)).apply {
            addRow(arrayOf<Any?>(1, display, Phone.CONTENT_ITEM_TYPE, "123 456", null, null, 33))
            addRow(
                arrayOf<Any?>(
                    1,
                    display,
                    Event.CONTENT_ITEM_TYPE,
                    "2001-05-03",
                    Event.TYPE_BIRTHDAY,
                    null,
                    null,
                )
            )
            addRow(arrayOf<Any?>(1, display, Nickname.CONTENT_ITEM_TYPE, "Nick", null, null, 33))
            addRow(
                arrayOf<Any?>(
                    1,
                    display,
                    Organization.CONTENT_ITEM_TYPE,
                    "Example",
                    null,
                    "Author",
                    33,
                )
            )
        }
    }
}
