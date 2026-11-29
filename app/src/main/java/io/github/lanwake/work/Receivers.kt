package io.github.lanwake.work

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.lanwake.LanWakeApp
import io.github.lanwake.R
import io.github.lanwake.data.DeviceStatus
import io.github.lanwake.data.Recurrence
import io.github.lanwake.data.Store
import io.github.lanwake.net.Reachability
import io.github.lanwake.widget.SshWidgetProvider
import io.github.lanwake.widget.WolWidgetProvider
import kotlinx.coroutines.launch

/** Roda [block] fora da thread principal mantendo o receiver vivo até terminar. */
fun BroadcastReceiver.runAsync(block: suspend () -> Unit) {
    val pending = goAsync()
    LanWakeApp.scope.launch {
        try { block() } finally { pending.finish() }
    }
}

class ScheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getStringExtra("id") ?: return
        runAsync {
            val s = Store.current.schedules.firstOrNull { it.id == id } ?: return@runAsync
            if (!s.enabled) return@runAsync
            val devices = s.deviceIds.mapNotNull { Store.device(it) }
            devices.forEach { Actions.wake(context, it) }
            if (s.notify && devices.isNotEmpty()) {
                Notifier.show(
                    context, context.getString(R.string.scheduler_title),
                    context.getString(R.string.scheduler_triggered, devices.joinToString { it.name }),
                )
            }
            val updated = Store.update { st ->
                st.copy(schedules = st.schedules.map {
                    if (it.id != id) it
                    else it.copy(lastRun = System.currentTimeMillis(), enabled = it.recurrence != Recurrence.ONCE)
                })
            }.schedules.first { it.id == id }
            Scheduling.arm(context, updated)
        }
    }
}

class MonitorReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getStringExtra("id") ?: return
        runAsync {
            val m = Store.current.monitors.firstOrNull { it.id == id } ?: return@runAsync
            val device = Store.device(m.deviceId)
            if (!m.enabled || device == null) return@runAsync
            val online = Reachability.check(device)
            DeviceStatus.set(device.id, online)
            val now = System.currentTimeMillis()
            var trigger = false
            Store.update { st ->
                st.copy(monitors = st.monitors.map { cur ->
                    if (cur.id != id) cur
                    else if (online) {
                        cur.copy(
                            failures = 0, alerted = false, online = true,
                            since = if (cur.online == true) cur.since else now,
                        )
                    } else {
                        val failures = cur.failures + 1
                        if (failures >= cur.threshold && !cur.alerted) trigger = true
                        cur.copy(
                            failures = failures,
                            alerted = cur.alerted || trigger,
                            online = if (failures >= cur.threshold) false else cur.online,
                            since = if (failures >= cur.threshold && cur.online != false) now else cur.since,
                        )
                    }
                })
            }
            if (trigger) {
                if (m.wakeDown) Actions.wake(context, device)
                if (m.notifyDown) {
                    val text = if (m.wakeDown) context.getString(R.string.monitor_down_wol, device.name)
                    else context.getString(R.string.monitor_down, device.name)
                    Notifier.show(context, context.getString(R.string.monitor_title), text, alert = true)
                }
            }
            WolWidgetProvider.updateAll(context)
            Store.current.monitors.firstOrNull { it.id == id }?.let { Scheduling.armMonitor(context, it) }
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    private val handled = setOf(
        Intent.ACTION_BOOT_COMPLETED,
        Intent.ACTION_MY_PACKAGE_REPLACED,
        "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED",
    )

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in handled) return
        runAsync {
            Scheduling.rescheduleAll(context)
            WolWidgetProvider.updateAll(context)
            SshWidgetProvider.updateAll(context)
        }
    }
}
