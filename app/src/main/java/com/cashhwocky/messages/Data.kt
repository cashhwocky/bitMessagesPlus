package com.cashhwocky.messages

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.provider.ContactsContract
import android.provider.Telephony
import android.telephony.SmsManager

data class Conv(val id: Long, val address: String, val snippet: String, val date: Long, val unread: Boolean)
data class Msg(val id: Long, val body: String, val date: Long, val mine: Boolean)

object SmsRepo {
    private val names = HashMap<String, String>()

    fun threads(ctx: Context): List<Conv> = try {
        val out = LinkedHashMap<Long, Conv>()
        ctx.contentResolver.query(
            Telephony.Sms.CONTENT_URI,
            arrayOf("_id", "thread_id", "address", "body", "date", "read", "type"),
            null, null, "date DESC"
        )?.use { c ->
            while (c.moveToNext()) {
                val t = c.getLong(1)
                if (t !in out) out[t] = Conv(
                    t, c.getString(2) ?: "Unknown", c.getString(3) ?: "", c.getLong(4),
                    c.getInt(5) == 0 && c.getInt(6) == 1
                )
            }
        }
        out.values.toList()
    } catch (e: Exception) { emptyList() }

    fun messages(ctx: Context, thread: Long, addr: String): List<Msg> = try {
        val out = ArrayList<Msg>()
        val sel = if (thread > 0) "thread_id=?" else "address=?"
        val arg = if (thread > 0) thread.toString() else addr
        ctx.contentResolver.query(
            Telephony.Sms.CONTENT_URI, arrayOf("_id", "body", "date", "type"),
            sel, arrayOf(arg), "date ASC"
        )?.use { c ->
            while (c.moveToNext()) out += Msg(c.getLong(0), c.getString(1) ?: "", c.getLong(2), c.getInt(3) != 1)
        }
        out
    } catch (e: Exception) { emptyList() }

    fun threadIdFor(ctx: Context, addr: String): Long =
        try { Telephony.Threads.getOrCreateThreadId(ctx, addr) } catch (e: Exception) { 0L }

    fun send(ctx: Context, to: String, text: String) {
        val sm = ctx.getSystemService(SmsManager::class.java)
        sm.sendMultipartTextMessage(to, null, sm.divideMessage(text), null, null)
        try {
            val v = ContentValues().apply {
                put(Telephony.Sms.ADDRESS, to); put(Telephony.Sms.BODY, text)
                put(Telephony.Sms.DATE, System.currentTimeMillis()); put(Telephony.Sms.READ, 1)
                put(Telephony.Sms.TYPE, Telephony.Sms.MESSAGE_TYPE_SENT)
            }
            ctx.contentResolver.insert(Telephony.Sms.Sent.CONTENT_URI, v)
        } catch (_: Exception) { /* only works while default SMS app */ }
    }

    fun markRead(ctx: Context, thread: Long) {
        if (thread <= 0) return
        try {
            val v = ContentValues().apply { put("read", 1) }
            ctx.contentResolver.update(Telephony.Sms.CONTENT_URI, v, "thread_id=? AND read=0", arrayOf(thread.toString()))
        } catch (_: Exception) {}
    }

    fun markUnread(ctx: Context, thread: Long) {
        if (thread <= 0) return
        try {
            ctx.contentResolver.query(
                Telephony.Sms.CONTENT_URI, arrayOf("_id"),
                "thread_id=?", arrayOf(thread.toString()), "date DESC LIMIT 1"
            )?.use { c ->
                if (c.moveToFirst()) {
                    val id = c.getLong(0)
                    val v = ContentValues().apply { put("read", 0) }
                    ctx.contentResolver.update(Uri.parse("content://sms/$id"), v, null, null)
                }
            }
        } catch (_: Exception) {}
    }

    fun deleteMessage(ctx: Context, msgId: Long): Boolean = try {
        if (msgId <= 0) false
        else ctx.contentResolver.delete(Uri.parse("content://sms/$msgId"), null, null) > 0
    } catch (e: Exception) { false }

    fun deleteThread(ctx: Context, thread: Long): Boolean = try {
        ctx.contentResolver.delete(Uri.parse("content://sms/conversations/$thread"), null, null) >= 0
    } catch (e: Exception) { false }

    fun name(ctx: Context, addr: String): String = names.getOrPut(addr) {
        try {
            val u = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(addr))
            ctx.contentResolver.query(u, arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME), null, null, null)
                ?.use { if (it.moveToFirst()) it.getString(0) else null } ?: addr
        } catch (e: Exception) { addr }
    }
}