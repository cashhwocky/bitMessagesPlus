package com.cashhwocky.messages

import android.Manifest
import android.app.Activity
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.provider.Telephony
import android.telephony.SmsMessage
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

class SmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_DELIVER_ACTION) return
        val parts = Telephony.Sms.Intents.getMessagesFromIntent(intent) ?: return
        if (parts.isEmpty()) return

        val grouped = LinkedHashMap<String, StringBuilder>()
        var ts = System.currentTimeMillis()
        parts.forEachIndexed { i, msg ->
            if (i == 0) ts = msg.timestampMillis
            val sender = msg.originatingAddress ?: "Unknown"
            grouped.getOrPut(sender) { StringBuilder() }.append(msg.displayMessageBody ?: msg.messageBody ?: "")
        }

        grouped.forEach { (sender, bodyBuilder) ->
            val body = bodyBuilder.toString()
            try {
                val values = ContentValues().apply {
                    put(Telephony.Sms.ADDRESS, sender)
                    put(Telephony.Sms.BODY, body)
                    put(Telephony.Sms.DATE, ts)
                    put(Telephony.Sms.READ, 0)
                    put(Telephony.Sms.SEEN, 0)
                }
                context.contentResolver.insert(Telephony.Sms.Inbox.CONTENT_URI, values)
            } catch (_: Exception) {}

            if (Prefs.notificationsOn(context)) {
                postNotification(context, sender, body)
            }
        }
    }

    private fun postNotification(ctx: Context, sender: String, body: String) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return

        val channelId = "sms_messages"
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(channelId) == null) {
            nm.createNotificationChannel(
                NotificationChannel(channelId, "Messages", NotificationManager.IMPORTANCE_HIGH)
            )
        }

        val name = SmsRepo.name(ctx, sender)
        val openIntent = Intent(ctx, MainActivity::class.java).apply {
            action = Intent.ACTION_SENDTO
            data = Uri.parse("smsto:$sender")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            ctx, sender.hashCode(), openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val content = if (Prefs.previewsOn(ctx)) body else "New message"
        val notif = NotificationCompat.Builder(ctx, channelId)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(name)
            .setContentText(content)
            .setStyle(NotificationCompat.BigTextStyle().bigText(content))
            .setAutoCancel(true)
            .setContentIntent(pi)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()

        NotificationManagerCompat.from(ctx).notify(sender.hashCode(), notif)
    }
}

class SmsSentReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val uriStr = intent.getStringExtra("msg_uri") ?: return
        try {
            val values = ContentValues().apply {
                if (resultCode == Activity.RESULT_OK) {
                    put(Telephony.Sms.TYPE, Telephony.Sms.MESSAGE_TYPE_SENT)
                } else {
                    put(Telephony.Sms.TYPE, Telephony.Sms.MESSAGE_TYPE_FAILED)
                    put(Telephony.Sms.STATUS, Telephony.Sms.STATUS_FAILED)
                }
            }
            context.contentResolver.update(Uri.parse(uriStr), values, null, null)
            context.contentResolver.notifyChange(Telephony.Sms.CONTENT_URI, null)
        } catch (_: Exception) {}
    }
}

class SmsDeliveredReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val uriStr = intent.getStringExtra("msg_uri") ?: return
        val pdu = intent.getByteArrayExtra("pdu")
        val format = intent.getStringExtra("format") ?: "3gpp"
        val delivered = if (pdu != null) {
            try {
                val msg = SmsMessage.createFromPdu(pdu, format)
                msg?.status == Telephony.Sms.STATUS_COMPLETE
            } catch (_: Exception) {
                resultCode == Activity.RESULT_OK
            }
        } else {
            resultCode == Activity.RESULT_OK
        }

        try {
            val values = ContentValues().apply {
                put(
                    Telephony.Sms.STATUS,
                    if (delivered) Telephony.Sms.STATUS_COMPLETE else Telephony.Sms.STATUS_FAILED
                )
            }
            context.contentResolver.update(Uri.parse(uriStr), values, null, null)
            context.contentResolver.notifyChange(Telephony.Sms.CONTENT_URI, null)
        } catch (_: Exception) {}
    }
}

class MmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        // Required for Android Default SMS app role eligibility
    }
}

class RespondService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val number = intent?.data?.schemeSpecificPart?.substringBefore('?')
        val text = intent?.getStringExtra(Intent.EXTRA_TEXT)
        if (!number.isNullOrBlank() && !text.isNullOrBlank()) {
            try { SmsRepo.send(this, number, text, false) } catch (_: Exception) {}
        }
        stopSelf(startId)
        return START_NOT_STICKY
    }
}