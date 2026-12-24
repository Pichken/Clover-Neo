package io.github.pichken.detelina.data

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.github.pichken.detelina.DetelinaApp
import io.github.pichken.detelina.MainActivity
import io.github.pichken.detelina.R
import io.github.pichken.detelina.core.Watched
import java.io.IOException
import java.util.concurrent.TimeUnit

private const val CHANNEL = "replies"
private const val WORK = "watcher"

/** Checks the followed threads in the background. Android allows this once every 15 minutes. */
class WatchWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        val app = applicationContext as DetelinaApp
        refreshWatched(app)
        if (!app.foreground.value && app.store.notifications.value) notifyNew(app)
        return Result.success()
    }
}

suspend fun refreshWatched(app: DetelinaApp) {
    for (watched in app.store.watched.value) {
        if (watched.dead) continue
        val posts = try {
            app.api.thread(watched.board, watched.no)
        } catch (e: NotFoundException) {
            null
        } catch (e: IOException) {
            continue
        }
        app.store.updateWatched(watched.board, watched.no) { it.updated(posts) }
    }
}

/** Starts or stops the background work, depending on whether there is anything to check. */
fun scheduleWatcher(context: Context, watched: List<Watched>) {
    val manager = WorkManager.getInstance(context)
    if (watched.any { !it.dead }) {
        val request = PeriodicWorkRequestBuilder<WatchWorker>(15, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setInitialDelay(15, TimeUnit.MINUTES)
            .build()
        manager.enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP, request)
    } else {
        manager.cancelUniqueWork(WORK)
    }
}

private fun notifyNew(app: DetelinaApp) {
    if (Build.VERSION.SDK_INT >= 33 &&
        ContextCompat.checkSelfPermission(app, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
    ) return

    val manager = NotificationManagerCompat.from(app)
    manager.createNotificationChannel(
        NotificationChannel(CHANNEL, "Novi odgovori", NotificationManager.IMPORTANCE_DEFAULT)
    )
    for (watched in app.store.watched.value) {
        // One notification until the thread is opened, not one for every reply
        if (watched.unread == 0 || watched.notified != watched.lastSeen) continue
        val url = app.api.site.webUrl(watched.board, watched.no)
        val id = (watched.board + watched.no).hashCode()
        val open = PendingIntent.getActivity(
            app, id, Intent(Intent.ACTION_VIEW, Uri.parse(url), app, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        manager.notify(
            id, NotificationCompat.Builder(app, CHANNEL)
                .setSmallIcon(R.drawable.ic_bookmark)
                .setContentTitle("/${watched.board}/ ${watched.title}")
                .setContentText("Novih odgovora: ${watched.unread}")
                .setContentIntent(open)
                .setAutoCancel(true)
                .build()
        )
        app.store.updateWatched(watched.board, watched.no) { it.copy(notified = it.lastSeen + 1) }
    }
}
