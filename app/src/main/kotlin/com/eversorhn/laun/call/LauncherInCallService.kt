package com.eversorhn.laun.call

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.InCallService
import android.telecom.VideoProfile
import androidx.core.app.NotificationCompat
import com.eversorhn.laun.R

/**
 * Launcher's in-call UI service. Android binds it only while Launcher is the default phone app
 * (Settings → PHONE → OWN CALL SCREEN). Ringing, audio routing and the call itself stay Telecom's —
 * this only shows the calls and forwards the buttons.
 */
class LauncherInCallService : InCallService() {

    override fun onCreate() {
        super.onCreate()
        CallManager.service = this
    }

    override fun onDestroy() {
        if (CallManager.service === this) CallManager.service = null
        super.onDestroy()
    }

    @Suppress("DEPRECATION")
    override fun onCallAdded(call: Call) {
        super.onCallAdded(call)
        CallManager.add(call)
        if (call.state == Call.STATE_RINGING) showIncomingNotification(call)
        // Outgoing calls start from Launcher itself (foreground), so this opens right away; for
        // incoming calls the full-screen notification above takes over when a start is blocked.
        runCatching { startActivity(Intent(this, CallActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)) }
    }

    override fun onCallRemoved(call: Call) {
        super.onCallRemoved(call)
        CallManager.remove(call)
        getSystemService(NotificationManager::class.java)?.cancel(NOTIFICATION_ID)
    }

    override fun onCallAudioStateChanged(audioState: CallAudioState?) {
        super.onCallAudioStateChanged(audioState)
        CallManager.audio.value = audioState
    }

    private fun showIncomingNotification(call: Call) {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Calls", NotificationManager.IMPORTANCE_HIGH).apply { setSound(null, null) })
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val open = PendingIntent.getActivity(this, 0, Intent(this, CallActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), flags)
        val answer = PendingIntent.getBroadcast(this, 1, Intent(this, CallActionReceiver::class.java).setAction(ACTION_ANSWER), flags)
        val decline = PendingIntent.getBroadcast(this, 2, Intent(this, CallActionReceiver::class.java).setAction(ACTION_DECLINE), flags)
        val who = call.details.handle?.schemeSpecificPart ?: "UNKNOWN"
        val n = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("INCOMING CALL")
            .setContentText(who)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setOngoing(true)
            .setFullScreenIntent(open, true)
            .setContentIntent(open)
            .addAction(0, "DECLINE", decline)
            .addAction(0, "ANSWER", answer)
            .build()
        runCatching { nm.notify(NOTIFICATION_ID, n) }
    }

    companion object {
        const val CHANNEL = "calls"
        const val NOTIFICATION_ID = 4711
        const val ACTION_ANSWER = "com.eversorhn.laun.call.ANSWER"
        const val ACTION_DECLINE = "com.eversorhn.laun.call.DECLINE"
    }
}

/** ANSWER / DECLINE from the incoming-call notification. */
class CallActionReceiver : BroadcastReceiver() {
    @Suppress("DEPRECATION")
    override fun onReceive(context: Context, intent: Intent) {
        val ringing = CallManager.calls.value.firstOrNull { it.state == Call.STATE_RINGING } ?: return
        when (intent.action) {
            LauncherInCallService.ACTION_ANSWER -> {
                ringing.answer(VideoProfile.STATE_AUDIO_ONLY)
                context.startActivity(Intent(context, CallActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            LauncherInCallService.ACTION_DECLINE -> ringing.reject(false, null)
        }
    }
}
