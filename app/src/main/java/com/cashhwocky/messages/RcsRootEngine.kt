package com.cashhwocky.messages

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import java.io.File
import kotlin.math.abs

object RcsRootEngine {
    private const val BUGLE_DB_DIR = "/data/data/com.google.android.apps.messaging/databases"

    fun checkRootAndBugle(): String {
        return try {
            val p = ProcessBuilder("su", "-c", "test -f $BUGLE_DB_DIR/bugle_db && echo OK || echo NO_DB")
                .redirectErrorStream(true)
                .start()
            val out = p.inputStream.bufferedReader().readText().trim()
            val code = p.waitFor()
            when {
                code != 0 -> "Root not granted (use Live RCS Bridge instead)"
                out.contains("OK") -> "Root + Google Jibe RCS DB connected"
                else -> "Root active, but Google Messages DB not found"
            }
        } catch (_: Exception) {
            "Root not available on this device"
        }
    }

    private fun copyBugleDb(ctx: Context): File? {
        return try {
            val targetDir = File(ctx.cacheDir, "rcs_sync").apply { mkdirs() }
            val cmd = "cp $BUGLE_DB_DIR/bugle_db* '${targetDir.absolutePath}/' 2>/dev/null; chmod 644 '${targetDir.absolutePath}/bugle_db'* 2>/dev/null"
            val p = ProcessBuilder("su", "-c", cmd).start()
            if (p.waitFor() != 0) return null
            val dbFile = File(targetDir, "bugle_db")
            if (dbFile.exists() && dbFile.length() > 0) dbFile else null
        } catch (_: Exception) {
            null
        }
    }

    fun getRcsThreadIds(ctx: Context): Set<Long> {
        val dbFile = copyBugleDb(ctx) ?: return emptySet()
        val rcsThreads = HashSet<Long>()
        var db: SQLiteDatabase? = null
        try {
            db = SQLiteDatabase.openDatabase(dbFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
            db.rawQuery(
                "SELECT DISTINCT c.sms_thread_id FROM messages m JOIN conversations c ON m.conversation_id = c._id WHERE m.message_protocol = 3 AND c.sms_thread_id > 0",
                null
            ).use { cur ->
                while (cur.moveToNext()) rcsThreads.add(cur.getLong(0))
            }
        } catch (_: Exception) {
        } finally {
            try { db?.close() } catch (_: Exception) {}
        }
        return rcsThreads
    }

    fun readThreadMessages(ctx: Context, threadId: Long, address: String): List<Msg> {
        val dbFile = copyBugleDb(ctx) ?: return emptyList()
        val out = ArrayList<Msg>()
        var db: SQLiteDatabase? = null
        try {
            db = SQLiteDatabase.openDatabase(dbFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
            val convIds = ArrayList<Long>()

            if (threadId > 0) {
                db.rawQuery("SELECT _id FROM conversations WHERE sms_thread_id = ?", arrayOf(threadId.toString())).use { c ->
                    while (c.moveToNext()) convIds.add(c.getLong(0))
                }
            }
            if (convIds.isEmpty()) {
                val digits = address.filter { it.isDigit() }.takeLast(10)
                if (digits.length >= 7) {
                    try {
                        db.rawQuery(
                            "SELECT _id FROM conversations WHERE participant_normalized_destination LIKE ?",
                            arrayOf("%$digits")
                        ).use { c ->
                            while (c.moveToNext()) convIds.add(c.getLong(0))
                        }
                    } catch (_: Exception) {}
                }
            }

            if (convIds.isEmpty()) return emptyList()
            val idList = convIds.joinToString(",")

            db.rawQuery(
                """
                SELECT m._id, m.sent_timestamp, m.received_timestamp, m.message_protocol, m.message_status,
                       GROUP_CONCAT(p.text, char(10)) AS body
                FROM messages m
                JOIN parts p ON p.message_id = m._id AND p.text IS NOT NULL AND p.text != ''
                WHERE m.conversation_id IN ($idList)
                GROUP BY m._id
                ORDER BY COALESCE(NULLIF(m.received_timestamp, 0), m.sent_timestamp) ASC
                """.trimIndent(),
                null
            ).use { c ->
                while (c.moveToNext()) {
                    val rawId = c.getLong(0)
                    val sentTs = c.getLong(1)
                    val recvTs = c.getLong(2)
                    val protocol = c.getInt(3)
                    val bugleStatus = c.getInt(4)
                    val body = c.getString(5) ?: continue
                    val ts = if (recvTs > 0) recvTs else sentTs
                    val mine = bugleStatus < 100
                    val isRcs = protocol == 3

                    val status = when {
                        !mine -> MsgStatus.DELIVERED
                        bugleStatus == 11 -> MsgStatus.READ
                        bugleStatus == 2 -> MsgStatus.DELIVERED
                        bugleStatus == 1 -> MsgStatus.SENT
                        bugleStatus in listOf(4, 5, 6, 7, 14) -> MsgStatus.SENDING
                        bugleStatus in listOf(8, 9, 12, 13, 15, 17, 18) -> MsgStatus.FAILED
                        else -> MsgStatus.SENT
                    }

                    // Offset IDs so they never collide with Telephony.Sms _id
                    out.add(Msg(id = 9_000_000_000L + rawId, body = body, date = ts, mine = mine, status = status, isRcs = isRcs))
                }
            }
        } catch (_: Exception) {
        } finally {
            try { db?.close() } catch (_: Exception) {}
        }
        return out
    }

    fun mergeMessages(smsMsgs: List<Msg>, rcsMsgs: List<Msg>): List<Msg> {
        if (rcsMsgs.isEmpty()) return smsMsgs
        val merged = ArrayList<Msg>(smsMsgs.size + rcsMsgs.size)
        val matchedRcsIdx = HashSet<Int>()

        for (sms in smsMsgs) {
            val matchIdx = rcsMsgs.indexOfFirst { r ->
                r.mine == sms.mine && r.body.trim() == sms.body.trim() && abs(r.date - sms.date) < 15_000L
            }
            if (matchIdx >= 0) {
                matchedRcsIdx.add(matchIdx)
                val r = rcsMsgs[matchIdx]
                merged.add(sms.copy(status = maxStatus(sms.status, r.status), isRcs = r.isRcs))
            } else {
                merged.add(sms)
            }
        }

        rcsMsgs.forEachIndexed { idx, r ->
            if (idx !in matchedRcsIdx) merged.add(r)
        }
        return merged.sortedBy { it.date }
    }

    private fun maxStatus(a: MsgStatus, b: MsgStatus): MsgStatus {
        val rank = mapOf(
            MsgStatus.FAILED to 0,
            MsgStatus.SENDING to 1,
            MsgStatus.SENT to 2,
            MsgStatus.DELIVERED to 3,
            MsgStatus.READ to 4
        )
        return if ((rank[b] ?: 0) >= (rank[a] ?: 0)) b else a
    }
}