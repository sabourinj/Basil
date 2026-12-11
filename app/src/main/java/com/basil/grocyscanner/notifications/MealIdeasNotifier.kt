package com.basil.grocyscanner.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.basil.grocyscanner.MainActivity
import com.basil.grocyscanner.R

/**
 * Meal ideas keep coming while you're elsewhere in Basil or in another app. When they're
 * ready (or a meal has been planned) and Plan isn't on screen, this says so; tapping it
 * goes back to Plan with the ideas open.
 */
class MealIdeasNotifier(private val context: Context) {

    companion object {
        const val CHANNEL_ID = "basil_meal_ideas"
        const val EXTRA_OPEN_MEAL_IDEAS = "extra_open_meal_ideas"
        private const val NOTIFICATION_ID = 3001
    }

    fun ideasReady(titles: List<String>) {
        val headline = if (titles.size == 1) "A meal idea is ready" else "${titles.size} meal ideas are ready"
        post(headline, titles.joinToString(", "))
    }

    fun ideasFailed(message: String) = post("Couldn't get meal ideas", message)

    fun mealPlanned(message: String) = post("Meal planned", message)

    /** Back on Plan: the news is on screen, so the notification goes. */
    fun clear() = NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)

    private fun post(title: String, text: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ActivityCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        ensureChannel()
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_OPEN_MEAL_IDEAS, true)
        }
        val pending = PendingIntent.getActivity(
            context,
            301,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_basil)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(pending)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Meal ideas", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "When meal ideas you asked for are ready"
                },
            )
        }
    }
}
