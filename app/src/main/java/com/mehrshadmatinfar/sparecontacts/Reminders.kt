package com.mehrshadmatinfar.sparecontacts

import android.Manifest
import android.app.*
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.*
import android.content.pm.PackageManager
import android.os.Build
import android.view.View
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.*
import com.mehrshadmatinfar.sparecontacts.data.ContactsDatabase
import com.mehrshadmatinfar.sparecontacts.data.SpareContact
import java.time.LocalDate
import java.time.LocalTime
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.*

val Context.settings: SharedPreferences
    get() = getSharedPreferences("display", Context.MODE_PRIVATE)
val Context.calendar
    get() = CalendarType.valueOf(settings.getString("calendar", "GREGORIAN")!!)
private const val CHANNEL = "birthdays"
private const val TASK = "birthday-check"

fun Context.reschedule() {
    val work = WorkManager.getInstance(this)
    if (settings.getBoolean("alerts", false)) {
        work.enqueueUniquePeriodicWork(
            TASK,
            ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<BirthdayWork>(1, TimeUnit.HOURS).build(),
        )
    } else work.cancelUniqueWork(TASK)
}

fun Context.refresh() {
    WorkManager.getInstance(this)
        .enqueueUniqueWork(
            "refresh-cards",
            ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<BirthdayWork>().build(),
        )
}

private fun Context.pending(id: Long, type: CalendarType): PendingIntent {
    val target =
        Intent(this, MainActivity::class.java)
            .setAction("birthday.$type.$id")
            .putExtra("contact", id)
            .putExtra("type", type.name)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    return PendingIntent.getActivity(
        this,
        0,
        target,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}

open class BirthdayWidget : AppWidgetProvider() {
    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (
            intent.action == AppWidgetManager.ACTION_APPWIDGET_UPDATE ||
                intent.action == AppWidgetManager.ACTION_APPWIDGET_OPTIONS_CHANGED
        )
            context.refresh()
    }
}

class JalaliWidget : BirthdayWidget()

class MiladiWidget : BirthdayWidget()

class CalendarReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (
            intent.action !in
                setOf(
                    Intent.ACTION_TIME_CHANGED,
                    Intent.ACTION_TIMEZONE_CHANGED,
                    Intent.ACTION_MY_PACKAGE_REPLACED,
                )
        )
            return
        context.reschedule()
        context.refresh()
    }
}

class BirthdayWork(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result =
        withContext(Dispatchers.IO) {
            val c = applicationContext
            val contacts = ContactsDatabase.get(c).contacts().all()
            val today = LocalDate.now()
            val manager = AppWidgetManager.getInstance(c)
            for (type in CalendarType.entries) {
                val widget =
                    if (type == CalendarType.JALALI) JalaliWidget::class.java
                    else MiladiWidget::class.java
                val ids = manager.getAppWidgetIds(ComponentName(c, widget))
                if (ids.isEmpty()) continue
                val list = upcoming(contacts, today, type)
                for (id in ids) {
                    val options = manager.getAppWidgetOptions(id)
                    val wide =
                        c.resources.configuration.orientation ==
                            android.content.res.Configuration.ORIENTATION_LANDSCAPE
                    val width =
                        options.getInt(
                            if (wide) AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH
                            else AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH,
                            250,
                        )
                    val height =
                        options.getInt(
                            if (wide) AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT
                            else AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT,
                            60,
                        )
                    val view = renderWidget(c, type, list, width, height)
                    manager.updateAppWidget(id, view)
                }
            }
            c.notifyToday(contacts, today)
            Result.success()
        }
}

private fun Context.notifyToday(contacts: List<SpareContact>, today: LocalDate) {
    if (!settings.getBoolean("alerts", false) || LocalTime.now().hour < 8) return
    if (
        Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
    )
        return
    val manager = getSystemService(NotificationManager::class.java) ?: return
    manager.createNotificationChannel(
        NotificationChannel(CHANNEL, "Birthdays", NotificationManager.IMPORTANCE_DEFAULT)
    )
    if (
        !manager.areNotificationsEnabled() ||
            manager.getNotificationChannel(CHANNEL).importance ==
                NotificationManager.IMPORTANCE_NONE
    )
        return
    val type = calendar
    val alerted = settings.getStringSet("sent-$today", emptySet()).orEmpty().toMutableSet()
    val edit = settings.edit()
    settings.all.keys
        .filter { it.startsWith("sent-") && it != "sent-$today" }
        .forEach { edit.remove(it) }
    for (event in upcoming(contacts, today, type).takeWhile { it.days == 0L }) {
        val contact = event.person
        if (!alerted.add(contact.id.toString())) continue
        val notification =
            NotificationCompat.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.cake)
                .setLargeIcon(contact.roundIcon())
                .setContentTitle("${contact.name} has a birthday today")
                .setContentText(fromDate(today, type).label())
                .setContentIntent(pending(contact.id, type))
                .setAutoCancel(true)
                .setOnlyAlertOnce(true)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .build()
        manager.notify(contact.id.toString(), 1, notification)
    }
    edit.putStringSet("sent-$today", alerted).apply()
}

// Initialize on first use, including when a widget starts the process before the UI.
class SpareApplication : Application(), Configuration.Provider {
    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().build()
}

internal fun renderWidget(
    c: Context,
    type: CalendarType,
    list: List<Occurrence>,
    width: Int,
    height: Int,
): RemoteViews {
    val columns =
        when {
            width in 1..144 -> 2
            width in 145..204 -> 3
            else -> 4
        }
    val rows = if (height >= 112 && list.size > columns) 2 else 1
    val view = RemoteViews(c.packageName, R.layout.widget)
    view.setOnClickPendingIntent(R.id.widget, c.pending(0, type))
    view.setViewVisibility(R.id.empty, if (list.isEmpty()) View.VISIBLE else View.GONE)
    view.setViewVisibility(R.id.top, if (list.isEmpty()) View.GONE else View.VISIBLE)
    view.setViewVisibility(R.id.bottom, if (rows == 2) View.VISIBLE else View.GONE)
    view.removeAllViews(R.id.top)
    view.removeAllViews(R.id.bottom)
    list.take(columns * rows).forEachIndexed { i, event ->
        val tile = RemoteViews(c.packageName, R.layout.tile)
        val date = fromDate(event.date, type)
        tile.setImageViewBitmap(R.id.photo, event.person.roundIcon())
        tile.setTextViewText(R.id.name, event.person.name)
        tile.setTextViewText(
            R.id.date,
            if (event.days == 0L) "Today" else "${date.day} " + type.monthName(date.month).take(3),
        )
        tile.setContentDescription(
            R.id.tile,
            "${event.person.name}, ${event.countdown}, ${date.label()}",
        )
        tile.setOnClickPendingIntent(R.id.tile, c.pending(event.person.id, type))
        view.addView(if (i < columns) R.id.top else R.id.bottom, tile)
    }
    return view
}
