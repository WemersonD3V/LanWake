package io.github.lanwake.work

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import io.github.lanwake.data.Monitor
import io.github.lanwake.data.Recurrence
import io.github.lanwake.data.Schedule
import io.github.lanwake.data.Store
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZonedDateTime

object Scheduling {

    fun zone(s: Schedule): ZoneId = runCatching { ZoneId.of(s.zoneId) }.getOrDefault(ZoneId.systemDefault())

    /** Próximo disparo estritamente depois de [now], ou null se não houver. */
    fun nextRun(s: Schedule, now: ZonedDateTime = ZonedDateTime.now(zone(s))): ZonedDateTime? {
        val z = zone(s)
        val from = now.withZoneSameInstant(z)
        val time = LocalTime.of(s.hour, s.minute)
        return when (s.recurrence) {
            Recurrence.ONCE -> {
                val date = s.dateEpochDay?.let { LocalDate.ofEpochDay(it) } ?: return null
                date.atTime(time).atZone(z).takeIf { it.isAfter(from) }
            }
            Recurrence.EVERY_MINUTES ->
                from.plusMinutes(s.everyMinutes.coerceAtLeast(1).toLong()).withSecond(0).withNano(0)
            Recurrence.HOURLY -> {
                val c = from.withMinute(s.minute).withSecond(0).withNano(0)
                if (c.isAfter(from)) c else c.plusHours(1)
            }
            Recurrence.DAILY -> {
                val c = from.toLocalDate().atTime(time).atZone(z)
                if (c.isAfter(from)) c else from.toLocalDate().plusDays(1).atTime(time).atZone(z)
            }
            Recurrence.WEEKLY -> {
                if (s.weekdays.isEmpty()) return null
                (0..7).asSequence()
                    .map { from.toLocalDate().plusDays(it.toLong()) }
                    .filter { it.dayOfWeek.value in s.weekdays }
                    .map { it.atTime(time).atZone(z) }
                    .firstOrNull { it.isAfter(from) }
            }
            Recurrence.MONTHLY -> (0..13).asSequence()
                .map { YearMonth.from(from).plusMonths(it.toLong()) }
                .map { ym -> ym.atDay(s.dayOfMonth.coerceIn(1, ym.lengthOfMonth())).atTime(time).atZone(z) }
                .firstOrNull { it.isAfter(from) }
        }
    }

    private fun alarms(context: Context) = context.getSystemService(AlarmManager::class.java)

    fun canScheduleExact(context: Context) =
        Build.VERSION.SDK_INT < 31 || alarms(context).canScheduleExactAlarms()

    private fun setAlarm(context: Context, atMillis: Long, pi: PendingIntent) {
        val am = alarms(context)
        if (canScheduleExact(context)) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, pi)
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, pi)
    }

    private fun scheduleIntent(context: Context, id: String) = PendingIntent.getBroadcast(
        context, 0,
        Intent(context, ScheduleReceiver::class.java).setData(Uri.parse("lanwake://schedule/$id")).putExtra("id", id),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun monitorIntent(context: Context, id: String) = PendingIntent.getBroadcast(
        context, 0,
        Intent(context, MonitorReceiver::class.java).setData(Uri.parse("lanwake://monitor/$id")).putExtra("id", id),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** Calcula, grava e arma o próximo disparo do agendamento. */
    fun arm(context: Context, s: Schedule) {
        val next = if (s.enabled) nextRun(s) else null
        val pi = scheduleIntent(context, s.id)
        if (next == null) alarms(context).cancel(pi) else setAlarm(context, next.toInstant().toEpochMilli(), pi)
        val at = next?.toInstant()?.toEpochMilli()
        Store.update { st -> st.copy(schedules = st.schedules.map { if (it.id == s.id) it.copy(nextRun = at) else it }) }
    }

    fun cancelSchedule(context: Context, id: String) = alarms(context).cancel(scheduleIntent(context, id))

    fun armMonitor(context: Context, m: Monitor, immediately: Boolean = false) {
        val pi = monitorIntent(context, m.id)
        if (!m.enabled) { alarms(context).cancel(pi); return }
        val delay = if (immediately) 5_000L else m.intervalMinutes.coerceAtLeast(1) * 60_000L
        setAlarm(context, System.currentTimeMillis() + delay, pi)
    }

    fun cancelMonitor(context: Context, id: String) = alarms(context).cancel(monitorIntent(context, id))

    fun rescheduleAll(context: Context) {
        Store.current.schedules.forEach { arm(context, it) }
        Store.current.monitors.forEach { armMonitor(context, it, immediately = true) }
    }

    fun formatInstant(millis: Long, zone: ZoneId = ZoneId.systemDefault()): String =
        java.time.format.DateTimeFormatter.ofLocalizedDateTime(java.time.format.FormatStyle.SHORT)
            .format(Instant.ofEpochMilli(millis).atZone(zone))
}
