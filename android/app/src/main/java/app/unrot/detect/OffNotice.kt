package app.unrot.detect

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import app.unrot.R

/**
 * "Unrot is off" notification, posted when the detector is switched off so it doesn't go quiet
 * unnoticed. Skipped silently if notifications aren't allowed.
 */
object OffNotice {
    private const val TAG = "UnrotOffNotice"
    private const val CHANNEL = "protection"
    private const val ID = 1

    /** Never throws: the detector is going away, and must not take the app with it. */
    fun show(context: Context) {
        try {
            post(context)
        } catch (e: RuntimeException) {
            Log.w(TAG, "Could not post the off notice", e)
        }
    }

    private fun post(context: Context) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val manager = NotificationManagerCompat.from(context)
        manager.createNotificationChannel(
            NotificationChannelCompat.Builder(CHANNEL, NotificationManagerCompat.IMPORTANCE_LOW)
                .setName("When Unrot is off")
                .build(),
        )
        val open = context.packageManager.getLaunchIntentForPackage(context.packageName)?.let {
            PendingIntent.getActivity(context, 0, it, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        }
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_unrot)
            .setContentTitle("Unrot is off")
            .setContentText("Your limits aren't being enforced.")
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        manager.notify(ID, notification)
    }

    fun cancel(context: Context) {
        NotificationManagerCompat.from(context).cancel(ID)
    }
}
