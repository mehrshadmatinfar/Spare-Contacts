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
    get() = applicationContext.getSharedPreferences("display", Context.MODE_PRIVATE)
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
            intent.action == AppWidgetManager.ACTION_APPWIDGET_DISABLED ||
                intent.action == AppWidgetManager.ACTION_APPWIDGET_UPDATE ||
                intent.action == AppWidgetManager.ACTION_APPWIDGET_OPTIONS_CHANGED
        )
            context.refresh()
    }
}

class JalaliWidget : BirthdayWidget()

class MiladiWidget : BirthdayWidget()

class MiladiSingleWidget : BirthdayWidget()

class MiladiPairWidget : BirthdayWidget()

class JalaliSingleWidget : BirthdayWidget()

class JalaliPairWidget : BirthdayWidget()

internal fun providers(type: CalendarType) =
    if (type == CalendarType.JALALI)
        listOf(
            JalaliSingleWidget::class.java to 1,
            JalaliPairWidget::class.java to 2,
            JalaliWidget::class.java to 4,
        )
    else
        listOf(
            MiladiSingleWidget::class.java to 1,
            MiladiPairWidget::class.java to 2,
            MiladiWidget::class.java to 4,
        )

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

// A triggered job is one-shot. Arm a successor after each change, even when the UI is closed.
private const val PHONE_CHANGES = "phone-changes"

private fun Context.watchContacts(active: Boolean, successor: Boolean = false) {
    val manager = WorkManager.getInstance(this)
    if (!active || !phoneLinked) {
        if (!successor) manager.cancelUniqueWork(PHONE_CHANGES)
        return
    }
    val constraints =
        Constraints.Builder()
            .addContentUriTrigger(android.provider.ContactsContract.AUTHORITY_URI, true)
            .setTriggerContentUpdateDelay(3, TimeUnit.SECONDS)
            .setTriggerContentMaxDelay(30, TimeUnit.SECONDS)
            .build()
    val next = OneTimeWorkRequestBuilder<PhoneChangeWork>().setConstraints(constraints).build()
    manager.enqueueUniqueWork(
        PHONE_CHANGES,
        if (successor) ExistingWorkPolicy.APPEND_OR_REPLACE else ExistingWorkPolicy.KEEP,
        next,
    )
}

class PhoneChangeWork(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result {
        val c = applicationContext
        if (c.phoneLinked) {
            c.watchContacts(true, true)
            c.refresh()
        }
        return Result.success()
    }
}

class BirthdayWork(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result =
        withContext(Dispatchers.IO) {
            val c = applicationContext
            val manager = AppWidgetManager.getInstance(c)
            val active =
                CalendarType.entries.flatMap { type ->
                    providers(type).map { (widget, size) -> Triple(type, widget, size) }
                }
            val enabled =
                c.settings.getBoolean("alerts", false) ||
                    active.any { manager.getAppWidgetIds(ComponentName(c, it.second)).isNotEmpty() }
            c.watchContacts(enabled)
            if (!enabled) return@withContext Result.success()
            val privatePeople = ContactsDatabase.get(c).contacts().all()
            val contacts =
                if (c.phoneLinked)
                    birthdaySources(
                        privatePeople,
                        runCatching { c.phoneBook() }
                            .getOrDefault(emptyList())
                            .filter { it.birthDay != null },
                    )
                else privatePeople
            val today = LocalDate.now()
            val schedules = mutableMapOf<CalendarType, List<Occurrence>>()
            for ((type, widget, size) in active) {
                val ids = manager.getAppWidgetIds(ComponentName(c, widget))
                if (ids.isEmpty()) continue
                val list = schedules.getOrPut(type) { upcoming(contacts, today, type) }
                for (id in ids) {
                    val options = manager.getAppWidgetOptions(id)
                    val wide =
                        c.resources.configuration.orientation ==
                            android.content.res.Configuration.ORIENTATION_LANDSCAPE
                    val width =
                        options.getInt(
                            if (wide) AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH
                            else AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH,
                            size * 65,
                        )
                    val height =
                        options.getInt(
                            if (wide) AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT
                            else AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT,
                            60,
                        )
                    val view = renderWidget(c, type, list, width, height, size)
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
                .setLargeIcon(contact.roundIcon(this))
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
    cells: Int =
        when {
            width < 100 -> 1
            width < 210 -> 2
            else -> 4
        },
): RemoteViews {
    val wide = cells == 4 && width !in 1..179
    val table = wide && !c.settings.getBoolean("portraitWidget", false)
    val smile = c.settings.getBoolean("widgetFaces", true)
    val count = if (wide) 4 else if (cells == 1 || width in 1..90) 1 else 2
    val sections = if (wide && height >= 112 && list.size > 4) 2 else 1
    val view = RemoteViews(c.packageName, if (table) R.layout.widget else R.layout.widget_compact)
    view.setOnClickPendingIntent(R.id.widget, c.pending(0, type))
    view.setViewVisibility(R.id.empty, if (list.isEmpty()) View.VISIBLE else View.GONE)
    view.setViewVisibility(R.id.top, if (list.isEmpty()) View.GONE else View.VISIBLE)
    view.setViewVisibility(R.id.bottom, if (sections == 2) View.VISIBLE else View.GONE)
    view.removeAllViews(R.id.top)
    view.removeAllViews(R.id.bottom)
    val lineHeight =
        (height.coerceAtLeast(48) - 4f) / sections / minOf(count, list.size.coerceAtLeast(1))
    list.take(count * sections).forEachIndexed { i, event ->
        val today = event.days == 0L
        val layout =
            when {
                !table -> R.layout.tile
                today -> R.layout.birthday_today
                else -> R.layout.birthday_row
            }
        val tile = RemoteViews(c.packageName, layout)
        val date = fromDate(event.date, type)
        val age =
            event.person.birthday?.convert(type)?.year?.let { date.year!! - it }?.takeIf { it >= 0 }
        val shortDate =
            listOf(date.month, date.day).joinToString("/") { it.toString().padStart(2, '0') }
        tile.setImageViewBitmap(R.id.photo, event.person.roundIcon(c, today, smile))
        tile.setTextViewText(R.id.name, event.person.name)
        if (table) {
            val size =
                minOf(lineHeight * .69f, width / 23f).coerceIn(7.5f, 14f) *
                    (if (today) 1.12f else 1f)
            for (field in listOf(R.id.name, R.id.age, R.id.date, R.id.countdown)) tile
                .setTextViewTextSize(field, android.util.TypedValue.COMPLEX_UNIT_DIP, size)
            tile.setTextViewText(R.id.date, shortDate)
            tile.setTextViewText(
                R.id.countdown,
                when (event.days) {
                    0L -> "Today"
                    1L -> "1 day"
                    else -> "${event.days} days"
                },
            )
            tile.setTextViewText(R.id.age, age?.toString().orEmpty())
        } else {
            if (today) {
                tile.setInt(R.id.tile, "setBackgroundResource", R.drawable.compact_today)
                tile.setTextViewTextSize(R.id.name, android.util.TypedValue.COMPLEX_UNIT_SP, 12f)
            } else tile.setViewPadding(R.id.photo, 0, 4, 0, 4)
            tile.setTextViewText(R.id.date, if (today) "Today" else shortDate)
        }
        val description =
            listOfNotNull(
                    event.person.name,
                    event.countdown,
                    date.label(),
                    age?.let { "Turns $it" },
                )
                .joinToString(", ")
        tile.setContentDescription(R.id.tile, description)
        tile.setOnClickPendingIntent(R.id.tile, c.pending(event.person.id, type))
        view.addView(if (i < count) R.id.top else R.id.bottom, tile)
    }
    return view
}
