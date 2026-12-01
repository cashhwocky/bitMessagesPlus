package com.cashhwocky.messages

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.telephony.SubscriptionManager
import android.telephony.ims.ImsManager
import androidx.core.content.ContextCompat
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object RcsMultiEngine {
    fun probeAospIms(ctx: Context): String {
        val isSys = (ctx.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
        val hasSingleReg = ContextCompat.checkSelfPermission(ctx, "android.permission.PERFORM_IMS_SINGLE_REGISTRATION") == PackageManager.PERMISSION_GRANTED
        val hasUce = ContextCompat.checkSelfPermission(ctx, "android.permission.ACCESS_RCS_USER_CAPABILITY_EXCHANGE") == PackageManager.PERMISSION_GRANTED
        if (Build.VERSION.SDK_INT < 30) return "Requires Android 11+ for AOSP ImsRcsManager"
        val imsOk = try {
            val ims = ctx.getSystemService(ImsManager::class.java)
            val subId = SubscriptionManager.getDefaultSmsSubscriptionId()
            ims != null && subId != SubscriptionManager.INVALID_SUBSCRIPTION_ID && ims.getImsRcsManager(subId) != null
        } catch (_: Exception) { false }
        return when {
            isSys && hasSingleReg -> "priv-app OK • IMS Single Registration active (UCE=$hasUce)"
            isSys -> "System app detected, add PERFORM_IMS_SINGLE_REGISTRATION to privapp-permissions"
            imsOk -> "Carrier IMS stack present • Bake APK into /system_ext/priv-app to bypass Play Integrity"
            else -> "User APK mode • Bake into /system_ext/priv-app for direct carrier IMS SIP/RCS"
        }
    }

    fun testMautrixBridge(baseUrl: String, token: String): String {
        val clean = baseUrl.trim().trimEnd('/')
        if (clean.isBlank()) return "Tap to set mautrix-gmessages / Matrix server URL"
        return try {
            val target = if (clean.contains("/_matrix")) clean else "$clean/_matrix/client/versions"
            val conn = (URL(target).openConnection() as HttpURLConnection).apply {
                connectTimeout = 6000; readTimeout = 6000
                if (token.isNotBlank()) setRequestProperty("Authorization", "Bearer ${token.trim()}")
            }
            val code = conn.responseCode; conn.disconnect()
            if (code in 200..299) "Connected to bridge (HTTP $code)" else "Bridge returned HTTP $code"
        } catch (e: Exception) { "Bridge error: ${e.message ?: "unreachable"}" }
    }

    private fun norm(num: String) = num.filter { it.isDigit() }.takeLast(10)
    private fun pairKey(a: String, b: String): String {
        val na = norm(a); val nb = norm(b)
        return if (na <= nb) "${na}_${nb}" else "${nb}_${na}"
    }

    fun testBitRcsServer(baseUrl: String): String {
        val clean = baseUrl.trim().trimEnd('/')
        if (clean.isBlank()) return "Tap to set Firebase RTDB URL + your phone number"
        return try {
            val conn = (URL("$clean/bitrcs_ping.json").openConnection() as HttpURLConnection).apply {
                connectTimeout = 6000; readTimeout = 6000
            }
            val code = conn.responseCode; conn.disconnect()
            if (code in 200..299) "bitRCS IP backend online (HTTP $code)" else "Backend HTTP $code"
        } catch (e: Exception) { "bitRCS error: ${e.message ?: "unreachable"}" }
    }

    fun sendBitRcsMessage(baseUrl: String, myNum: String, toNum: String, body: String): Boolean {
        val clean = baseUrl.trim().trimEnd('/')
        val me = norm(myNum); val them = norm(toNum)
        if (clean.isBlank() || me.length < 7 || them.length < 7) return false
        return try {
            val now = System.currentTimeMillis()
            val payload = JSONObject().apply {
                put("from", me); put("to", them); put("body", body); put("date", now); put("status", "DELIVERED")
            }.toString()
            val conn = (URL("$clean/bitrcs/${pairKey(me, them)}/$now.json").openConnection() as HttpURLConnection).apply {
                requestMethod = "PUT"; doOutput = true; connectTimeout = 6000; readTimeout = 6000
                setRequestProperty("Content-Type", "application/json")
            }
            conn.outputStream.use { it.write(payload.toByteArray()) }
            val ok = conn.responseCode in 200..299; conn.disconnect()
            ok
        } catch (_: Exception) { false }
    }

    fun syncBitRcsThread(baseUrl: String, myNum: String, otherNum: String, markIncomingRead: Boolean): List<Msg> {
        val clean = baseUrl.trim().trimEnd('/')
        val me = norm(myNum); val them = norm(otherNum)
        if (clean.isBlank() || me.length < 7 || them.length < 7) return emptyList()
        val key = pairKey(me, them)
        val out = ArrayList<Msg>()
        try {
            val conn = (URL("$clean/bitrcs/$key.json").openConnection() as HttpURLConnection).apply {
                connectTimeout = 6000; readTimeout = 6000
            }
            if (conn.responseCode !in 200..299) { conn.disconnect(); return emptyList() }
            val raw = conn.inputStream.bufferedReader().readText(); conn.disconnect()
            if (raw.isBlank() || raw == "null") return emptyList()
            val root = JSONObject(raw)
            val keys = root.keys()
            while (keys.hasNext()) {
                val idKey = keys.next()
                val obj = root.optJSONObject(idKey) ?: continue
                val mine = obj.optString("from") == me
                val body = obj.optString("body")
                val date = obj.optLong("date", idKey.toLongOrNull() ?: System.currentTimeMillis())
                val status = when (obj.optString("status", "DELIVERED")) {
                    "READ" -> MsgStatus.READ; "DELIVERED" -> MsgStatus.DELIVERED; else -> MsgStatus.SENT
                }
                if (!mine && markIncomingRead && status != MsgStatus.READ) markRead(clean, key, idKey)
                out.add(Msg(8_000_000_000L + (idKey.toLongOrNull() ?: date.hashCode().toLong()), body, date, mine, status, true))
            }
        } catch (_: Exception) {}
        return out.sortedBy { it.date }
    }

    private fun markRead(cleanBase: String, pairKey: String, msgKey: String) {
        try {
            val conn = (URL("$cleanBase/bitrcs/$pairKey/$msgKey/status.json").openConnection() as HttpURLConnection).apply {
                requestMethod = "PUT"; doOutput = true; connectTimeout = 4000; readTimeout = 4000
                setRequestProperty("Content-Type", "application/json")
            }
            conn.outputStream.use { it.write("\"READ\"".toByteArray()) }
            conn.responseCode; conn.disconnect()
        } catch (_: Exception) {}
    }
}