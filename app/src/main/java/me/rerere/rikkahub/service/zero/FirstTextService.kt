package me.rerere.rikkahub.service.zero

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import me.rerere.rikkahub.R
import me.rerere.rikkahub.RouteActivity
import me.rerere.rikkahub.TEXTS_FIRST_NOTIFICATION_CHANNEL_ID
import org.koin.android.ext.android.inject

/**
 * Keeps time for contacts that write by themselves. Android runs background work every 15 minutes at
 * best, so anything shorter needs a service with a notification. It ends when nobody is on a schedule.
 */
class FirstTextService : Service() {
    private val texter: FirstTexter by inject()
    private val store: ZeroChatStore by inject()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var loop: Job? = null
    private var awake: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!goForeground()) return START_NOT_STICKY
        if (loop?.isActive != true) loop = scope.launch { keepTime() }
        return START_STICKY
    }

    @SuppressLint("WakelockTimeout") // held exactly as long as the user wants to be texted
    private suspend fun keepTime() {
        if (awake == null) awake = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "zerochat:texts_first").also { it.acquire() }
        while (store.state.value.textEvery.isNotEmpty()) {
            try {
                texter.tick()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                Log.w("FirstTextService", "Could not text first", e)
            }
            delay(CHECK_MS)
        }
        stopSelf()
    }

    private fun goForeground(): Boolean = try {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, RouteActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(this, TEXTS_FIRST_NOTIFICATION_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Contacts can text you first")
            .setContentText("Turn it off in a chat: menu, More, Texts me first")
            .setContentIntent(open).setOngoing(true).setOnlyAlertOnce(true).setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
        val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        ServiceCompat.startForeground(this, NOTIFICATION, notification, type)
        true
    } catch (e: Exception) {
        Log.w("FirstTextService", "Not allowed to run in the background", e)
        stopSelf()
        false
    }

    override fun onDestroy() {
        scope.cancel()
        awake?.takeIf { it.isHeld }?.release()
        super.onDestroy()
    }

    companion object {
        private const val NOTIFICATION = 2003
        private const val CHECK_MS = 5_000L

        /** Starts the service when someone is on a schedule. It stops by itself. */
        fun sync(context: Context, store: ZeroChatStore) {
            if (store.state.value.textEvery.isEmpty()) return
            // Refused when the app isn't on screen; it is tried again the next time it is.
            runCatching { ContextCompat.startForegroundService(context, Intent(context, FirstTextService::class.java)) }
                .onFailure { Log.w("FirstTextService", "Could not start", it) }
        }
    }
}
