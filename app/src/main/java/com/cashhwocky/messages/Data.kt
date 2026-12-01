package com.cashhwocky.messages

import android.app.PendingIntent
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.ContactsContract
import android.provider.Telephony
import android.telephony.SmsManager

enum class MsgStatus { SENDING, SENT, DELIVERED, READ, FAILED }

data class Conv(
    val id: Long,
    val address: String,
    val snippet: String,
    val date: Long,
    val unread: Boolean,
    val isRcs: Boolean = false
)

data class Msg(
    val id: Long,
    val body: String,
    val date: Long,
    val mine: Boolean,
    val status: MsgStatus = MsgStatus.SENT,
    val isRcs: Boolean = false
)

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
            Telephony.Sms.CONTENT_URI, arrayOf("_id", "body", "date", "type", "status"),
            sel, arrayOf(arg), "date ASC"
        )?.use { c ->
            while (c.moveToNext()) {
                val type = c.getInt(3)
                val rawStatus = c.getInt(4)
                val mine = type != Telephony.Sms.MESSAGE_TYPE_INBOX
                val status = when {
                    !mine -> MsgStatus.DELIVERED
                    type == Telephony.Sms.MESSAGE_TYPE_FAILED || rawStatus == Telephony.Sms.STATUS_FAILED -> MsgStatus.FAILED
                    type == Telephony.Sms.MESSAGE_TYPE_OUTBOX || type == Telephony.Sms.MESSAGE_TYPE_QUEUED -> MsgStatus.SENDING
                    rawStatus == Telephony.Sms.STATUS_COMPLETE -> MsgStatus.DELIVERED
                    else -> MsgStatus.SENT
                }
                out += Msg(c.getLong(0), c.getString(1) ?: "", c.getLong(2), mine, status, false)
            }
        }
        out
    } catch (e: Exception) { emptyList() }

    fun threadIdFor(ctx: Context, addr: String): Long =
        try { Telephony.Threads.getOrCreateThreadId(ctx, addr) } catch (e: Exception) { 0L }

    fun send(ctx: Context, to: String, text: String, requestDeliveryReport: Boolean = true) {
        val sm = ctx.getSystemService(SmsManager::class.java) ?: return
        val parts = sm.divideMessage(text)

        var insertedUri: Uri? = null
        try {
            val v = ContentValues().apply {
                put(Telephony.Sms.ADDRESS, to)
                put(Telephony.Sms.BODY, text)
                put(Telephony.Sms.DATE, System.currentTimeMillis())
                put(Telephony.Sms.READ, 1)
                put(Telephony.Sms.TYPE, Telephony.Sms.MESSAGE_TYPE_OUTBOX)
                put(
                    Telephony.Sms.STATUS,
                    if (requestDeliveryReport) Telephony.Sms.STATUS_PENDING else Telephony.Sms.STATUS_NONE
                )
            }
            insertedUri = ctx.contentResolver.insert(Telephony.Sms.Sent.CONTENT_URI, v)
        } catch (_: Exception) { /* only works while default SMS app */ }

        val mutFlag = if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
        val reqBase = (System.currentTimeMillis() and 0xFFFFFF).toInt()
        val sentIntents = ArrayList<PendingIntent>(parts.size)
        val deliveryIntents = if (requestDeliveryReport) ArrayList<PendingIntent>(parts.size) else null

        for (i in parts.indices) {
            val sentIntent = Intent(ctx, SmsSentReceiver::class.java).apply {
                insertedUri?.let { putExtra("msg_uri", it.toString()) }
            }
            sentIntents.add(
                PendingIntent.getBroadcast(
                    ctx, reqBase + i, sentIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or mutFlag
                )
            )
            if (deliveryIntents != null) {
                val delivIntent = Intent(ctx, SmsDeliveredReceiver::class.java).apply {
                    insertedUri?.let { putExtra("msg_uri", it.toString()) }
                }
                deliveryIntents.add(
                    PendingIntent.getBroadcast(
                        ctx, reqBase + 1000 + i, delivIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or mutFlag
                    )
                )
            }
        }

        sm.sendMultipartTextMessage(to, null, parts, sentIntents, deliveryIntents)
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