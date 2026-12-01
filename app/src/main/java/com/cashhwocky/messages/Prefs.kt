package com.cashhwocky.messages

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

class Pref<T : Any>(private val sp: SharedPreferences, private val key: String, def: T) {
    @Suppress("UNCHECKED_CAST")
    var value: T by mutableStateOf(
        when (def) {
            is Boolean -> sp.getBoolean(key, def)
            is Int -> sp.getInt(key, def)
            is String -> sp.getString(key, def) ?: def
            else -> sp.getFloat(key, def as Float)
        } as T
    )
        private set

    fun set(v: T) {
        value = v
        sp.edit().apply {
            when (v) {
                is Boolean -> putBoolean(key, v)
                is Int -> putInt(key, v)
                is String -> putString(key, v)
                is Float -> putFloat(key, v)
            }
        }.apply()
    }
}

enum class PinResult { PINNED, UNPINNED, FULL }

class Prefs(ctx: Context) {
    private val sp = ctx.getSharedPreferences("prefs", Context.MODE_PRIVATE)
    val theme = Pref(sp, "theme", 0)
    val dynamic = Pref(sp, "dynamic", true)
    val textScale = Pref(sp, "textScale", 1f)
    val compact = Pref(sp, "compact", false)
    val anim = Pref(sp, "anim", true)
    val enterSends = Pref(sp, "enterSends", false)
    val previews = Pref(sp, "previews", true)
    val notifications = Pref(sp, "notifications", true)
    val confirmDelete = Pref(sp, "confirmDelete", true)

    val autoCheckUpdates = Pref(sp, "autoCheckUpdates", true)

    val rcsBridge = Pref(sp, "rcsBridge", false)
    val rcsRootSync = Pref(sp, "rcsRootSync", false)
    val aospImsProbe = Pref(sp, "aospImsProbe", false)
    val mautrixEnabled = Pref(sp, "mautrixEnabled", false)
    val mautrixUrl = Pref(sp, "mautrixUrl", "")
    val mautrixToken = Pref(sp, "mautrixToken", "")
    val bitRcsEnabled = Pref(sp, "bitRcsEnabled", false)
    val bitRcsUrl = Pref(sp, "bitRcsUrl", "")
    val myPhone = Pref(sp, "myPhone", "")
    val deliveryReports = Pref(sp, "deliveryReports", true)
    val showReceipts = Pref(sp, "showReceipts", true)

    var pinnedIds by mutableStateOf(loadPinned())
        private set
    var reactions by mutableStateOf(loadReactions())
        private set

    private fun loadPinned(): List<Long> {
        val raw = sp.getString("pinned_threads", "") ?: ""
        return if (raw.isBlank()) emptyList() else raw.split(",").mapNotNull { it.toLongOrNull() }.take(6)
    }

    fun togglePin(threadId: Long): PinResult {
        val cur = pinnedIds.toMutableList()
        val res = if (cur.contains(threadId)) { cur.remove(threadId); PinResult.UNPINNED }
        else if (cur.size >= 6) return PinResult.FULL
        else { cur.add(threadId); PinResult.PINNED }
        pinnedIds = cur
        sp.edit().putString("pinned_threads", cur.joinToString(",")).apply()
        return res
    }

    fun unpin(threadId: Long) {
        if (!pinnedIds.contains(threadId)) return
        val upd = pinnedIds.filterNot { it == threadId }
        pinnedIds = upd
        sp.edit().putString("pinned_threads", upd.joinToString(",")).apply()
    }

    private fun loadReactions(): Map<Long, String> {
        val raw = sp.getString("msg_reactions", "") ?: ""
        if (raw.isBlank()) return emptyMap()
        return raw.split("|").mapNotNull { e ->
            val p = e.split(":", limit = 2)
            val id = p.getOrNull(0)?.toLongOrNull()
            val em = p.getOrNull(1)
            if (id != null && !em.isNullOrBlank()) id to em else null
        }.toMap()
    }

    fun toggleReaction(msgId: Long, emoji: String?) {
        val map = reactions.toMutableMap()
        if (emoji == null || map[msgId] == emoji) map.remove(msgId) else map[msgId] = emoji
        reactions = map
        sp.edit().putString("msg_reactions", map.entries.joinToString("|") { "${it.key}:${it.value}" }).apply()
    }

    companion object {
        fun notificationsOn(ctx: Context) = ctx.getSharedPreferences("prefs", Context.MODE_PRIVATE).getBoolean("notifications", true)
        fun previewsOn(ctx: Context) = ctx.getSharedPreferences("prefs", Context.MODE_PRIVATE).getBoolean("previews", true)
    }
}