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
            else -> sp.getFloat(key, def as Float)
        } as T
    )
        private set

    fun set(v: T) {
        value = v
        sp.edit().apply {
            when (v) { is Boolean -> putBoolean(key, v); is Int -> putInt(key, v); is Float -> putFloat(key, v) }
        }.apply()
    }
}

class Prefs(ctx: Context) {
    private val sp = ctx.getSharedPreferences("prefs", Context.MODE_PRIVATE)
    val theme = Pref(sp, "theme", 0)            // 0 system, 1 light, 2 dark
    val dynamic = Pref(sp, "dynamic", true)
    val textScale = Pref(sp, "textScale", 1f)
    val compact = Pref(sp, "compact", false)
    val anim = Pref(sp, "anim", true)
    val enterSends = Pref(sp, "enterSends", false)
    val previews = Pref(sp, "previews", true)
    val notifications = Pref(sp, "notifications", true)
    val confirmDelete = Pref(sp, "confirmDelete", true)

    companion object {
        fun notificationsOn(ctx: Context) =
            ctx.getSharedPreferences("prefs", Context.MODE_PRIVATE).getBoolean("notifications", true)
        fun previewsOn(ctx: Context) =
            ctx.getSharedPreferences("prefs", Context.MODE_PRIVATE).getBoolean("previews", true)
    }
}