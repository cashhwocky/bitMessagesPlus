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

    var updateInfo by mutableStateOf<UpdateInfo?>(null)
    var showUpdateScreen by mutableStateOf(false)
    var checkingUpdate by mutableStateOf(false)
    var updateStatus by mutableStateOf("Installed v${BuildConfig.VERSION_NAME}")

    var rootStatus by mutableStateOf("Tap toggle to check Root + Google Jibe DB")
    var aospStatus by mutableStateOf("Tap to probe Carrier IMS Single Registration")
    var mautrixStatus by mutableStateOf("Self-hosted mautrix-gmessages / Matrix relay")
    var bitRcsStatus by mutableStateOf("Zero-Google Firebase RTDB IP engine (no Play Integrity)")

    private var curId = -1L
    private var curAddr = ""

    private val obs = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) { refresh() }
    }

    init {
        try { app.contentResolver.registerContentObserver(Uri.parse("content://sms"), true, obs) } catch (_: Exception) {}
        if (prefs.rcsRootSync.value) checkRootStatus()
        if (prefs.aospImsProbe.value) runAospProbe()
    }
    override fun onCleared() {
        try { app.contentResolver.unregisterContentObserver(obs) } catch (_: Exception) {}
    }

    fun checkUpdates(manual: Boolean = false) = viewModelScope.launch {
        if (checkingUpdate) return@launch
        checkingUpdate = true
        if (manual) updateStatus = "Checking GitHub Releases..."
        val res = GitHubUpdater.checkLatest()
        checkingUpdate = false
        res.onSuccess { info ->
            if (info != null) {
                updateInfo = info
                updateStatus = "New update ready: ${info.tag}"
                showUpdateScreen = true
            } else {
                updateStatus = "Up to date (v${BuildConfig.VERSION_NAME})"
            }
        }.onFailure { e ->
            if (manual) updateStatus = "Check failed: ${e.message ?: "offline"}"
        }
    }

    fun checkRootStatus() = viewModelScope.launch {
        rootStatus = withContext(Dispatchers.IO) { RcsRootEngine.checkRootAndBugle() }
    }

    fun runAospProbe() = viewModelScope.launch {
        aospStatus = withContext(Dispatchers.IO) { RcsMultiEngine.probeAospIms(app) }
    }

    fun runMautrixTest() = viewModelScope.launch {
        mautrixStatus = "Testing bridge..."
        mautrixStatus = withContext(Dispatchers.IO) {
            RcsMultiEngine.testMautrixBridge(prefs.mautrixUrl.value, prefs.mautrixToken.value)
        }
    }

    fun runBitRcsTest() = viewModelScope.launch {
        bitRcsStatus = "Testing bitRCS server..."
        bitRcsStatus = withContext(Dispatchers.IO) {
            RcsMultiEngine.testBitRcsServer(prefs.bitRcsUrl.value)
        }
    }

    fun refresh() = viewModelScope.launch {
        val rawThreads = withContext(Dispatchers.IO) { SmsRepo.threads(app) }
        val rcsIds = if (prefs.rcsRootSync.value) {
            withContext(Dispatchers.IO) { RcsRootEngine.getRcsThreadIds(app) }
        } else emptySet()

        threads = rawThreads.map { it.copy(isRcs = it.id in rcsIds) }
        loaded = true

        if (curAddr.isNotEmpty()) {
            var combined = withContext(Dispatchers.IO) { SmsRepo.messages(app, curId, curAddr) }
            if (prefs.rcsRootSync.value) {
                val rcsList = withContext(Dispatchers.IO) { RcsRootEngine.readThreadMessages(app, curId, curAddr) }
                combined = RcsRootEngine.mergeMessages(combined, rcsList)
            }
            if (prefs.bitRcsEnabled.value && prefs.bitRcsUrl.value.isNotBlank() && prefs.myPhone.value.isNotBlank()) {
                val ipList = withContext(Dispatchers.IO) {
                    RcsMultiEngine.syncBitRcsThread(prefs.bitRcsUrl.value, prefs.myPhone.value, curAddr, true)
                }
                combined = RcsRootEngine.mergeMessages(combined, ipList)
            }
            msgs = combined
        }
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
        val wantDelivery = prefs.deliveryReports.value
        val useBitRcs = prefs.bitRcsEnabled.value && prefs.bitRcsUrl.value.isNotBlank() && prefs.myPhone.value.isNotBlank()
        viewModelScope.launch(Dispatchers.IO) {
            var sentOverIp = false
            if (useBitRcs) {
                sentOverIp = RcsMultiEngine.sendBitRcsMessage(prefs.bitRcsUrl.value, prefs.myPhone.value, a, t)
            }
            if (!sentOverIp) {
                try { SmsRepo.send(app, a, t, wantDelivery) } catch (_: Exception) {}
            }
            withContext(Dispatchers.Main) {
                if (sentOverIp) {
                    refresh()
                } else if (msgs.none { it.body == t && it.mine && System.currentTimeMillis() - it.date < 5000 }) {
                    msgs = msgs + Msg(-System.nanoTime(), t, System.currentTimeMillis(), true, MsgStatus.SENT, false)
                }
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
        if (!ok) msgs = msgs.filterNot { it.id == msgId }
        refresh()
        onResult(ok)
    }

    fun delete(id: Long) = viewModelScope.launch {
        prefs.unpin(id)
        withContext(Dispatchers.IO) { SmsRepo.deleteThread(app, id) }
        refresh()
    }
}