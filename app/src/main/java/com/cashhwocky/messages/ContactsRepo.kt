package com.cashhwocky.messages

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.ContactsContract
import androidx.core.content.ContextCompat

data class ContactEntry(
    val id: String,
    val name: String,
    val phone: String,
    val label: String
)

object ContactsRepo {
    fun hasPermission(ctx: Context): Boolean =
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    fun search(ctx: Context, query: String): List<ContactEntry> {
        if (!hasPermission(ctx)) return emptyList()
        val trimmed = query.trim()
        val out = ArrayList<ContactEntry>()
        val seen = HashSet<String>()

        val uri = if (trimmed.isBlank()) {
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI
        } else {
            ContactsContract.CommonDataKinds.Phone.CONTENT_FILTER_URI
                .buildUpon()
                .appendPath(trimmed)
                .build()
        }

        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone._ID,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY,
            ContactsContract.CommonDataKinds.Phone.NUMBER,
            ContactsContract.CommonDataKinds.Phone.TYPE,
            ContactsContract.CommonDataKinds.Phone.LABEL
        )

        try {
            ctx.contentResolver.query(
                uri,
                projection,
                null,
                null,
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY} ASC"
            )?.use { c ->
                val idxId = c.getColumnIndex(ContactsContract.CommonDataKinds.Phone._ID)
                val idxName = c.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY)
                val idxNum = c.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                val idxType = c.getColumnIndex(ContactsContract.CommonDataKinds.Phone.TYPE)
                val idxLabel = c.getColumnIndex(ContactsContract.CommonDataKinds.Phone.LABEL)

                while (c.moveToNext() && out.size < 60) {
                    val rawNum = if (idxNum >= 0) c.getString(idxNum)?.trim().orEmpty() else ""
                    if (rawNum.isBlank()) continue
                    val normKey = rawNum.filter { it.isDigit() }.ifEmpty { rawNum }
                    if (!seen.add(normKey)) continue

                    val name = if (idxName >= 0) c.getString(idxName)?.trim().orEmpty() else ""
                    val typeInt = if (idxType >= 0) c.getInt(idxType) else ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE
                    val customLabel = if (idxLabel >= 0) c.getString(idxLabel) else null
                    val typeLabel = ContactsContract.CommonDataKinds.Phone.getTypeLabel(ctx.resources, typeInt, customLabel)?.toString() ?: "Phone"

                    out.add(
                        ContactEntry(
                            id = if (idxId >= 0) c.getString(idxId).orEmpty() else normKey,
                            name = name.ifBlank { rawNum },
                            phone = rawNum,
                            label = typeLabel
                        )
                    )
                }
            }
        } catch (_: Exception) {}

        return out
    }
}