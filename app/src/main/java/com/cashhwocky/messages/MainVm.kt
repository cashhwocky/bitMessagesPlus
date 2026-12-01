package com.cashhwocky.messages

import android.app.Application
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainVm(private val app: Application) : AndroidViewModel(app) {
    val prefs = Prefs(app)
    var threads by mutableStateOf<List<Conv>>(emptyList())
    var msgs by mutableStateOf<List<Msg>>(emptyList())
    var loaded by mutableStateOf(false)
    var forwardDraft by mutableStateOf("")
    private var curId = -1L
    private var curAddr = ""

    private val obs = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) { refresh() }
    }

    init {
        try { app.contentResolver.registerContentObserver(Uri.parse("content://sms"), true, obs) } catch (_: Exception) {}
    }
    override fun onCleared() {
        try { app.contentResolver.unregisterContentObserver(obs) } catch (_: Exception) {}
    }

    fun refresh() = viewModelScope.launch {
        val t = withContext(Dispatchers.IO) { SmsRepo.threads(app) }
        threads = t; loaded = true
        if (curAddr.isNotEmpty()) msgs = withContext(Dispatchers.IO) { SmsRepo.messages(app, curId, curAddr) }
    }

    fun open(id: Long, addr: String) {
        curId = id; curAddr = addr; msgs = emptyList()
        viewModelScope.launch(Dispatchers.IO) { SmsRepo.markRead(app, id) }
        refresh()
    }

    fun close() { curId = -1; curAddr = "" }

    fun send(text: String) {
        val a = curAddr; val t = text.trim()
        if (a.isEmpty() || t.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            try { SmsRepo.send(app, a, t) } catch (_: Exception) {}
            withContext(Dispatchers.Main) {
                if (msgs.none { it.body == t && it.mine && System.currentTimeMillis() - it.date < 5000 })
                    msgs = msgs + Msg(-System.nanoTime(), t, System.currentTimeMillis(), true)
            }
        }
    }

    fun toggleRead(conv: Conv) = viewModelScope.launch {
        withContext(Dispatchers.IO) {
            if (conv.unread) SmsRepo.markRead(app, conv.id) else SmsRepo.markUnread(app, conv.id)
        }
        refresh()
    }

    fun deleteMessage(msgId: Long, onResult: (Boolean) -> Unit) = viewModelScope.launch {
        val ok = withContext(Dispatchers.IO) { SmsRepo.deleteMessage(app, msgId) }
        if (!ok) {
            msgs = msgs.filterNot { it.id == msgId }
        }
        refresh()
        onResult(ok)
    }

    fun delete(id: Long) = viewModelScope.launch {
        prefs.unpin(id)
        withContext(Dispatchers.IO) { SmsRepo.deleteThread(app, id) }
        refresh()
    }
}