package es.vidacontigo

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

object Alarms {
    const val CH = "avisos"

    fun channel(c: Context) {
        if (Build.VERSION.SDK_INT >= 26)
            c.getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(CH, "Avisos", NotificationManager.IMPORTANCE_HIGH).apply { description = "Medicación y recordatorios" })
    }

    fun medIds(m: Med) = m.times.map { "m${m.id}$it" }
    private fun intent(c: Context) = Intent(c, AlarmReceiver::class.java)

    @SuppressLint("ScheduleExactAlarm")
    private fun set(c: Context, id: String, at: LocalDateTime, title: String, body: String, key: String?) {
        val am = c.getSystemService(AlarmManager::class.java)
        val pi = PendingIntent.getBroadcast(c, id.hashCode(), intent(c).putExtra("t", title).putExtra("b", body).putExtra("k", key),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val ms = at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, pi)
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, pi)
    }

    fun cancel(c: Context, vararg ids: String) {
        val am = c.getSystemService(AlarmManager::class.java)
        ids.forEach { id ->
            PendingIntent.getBroadcast(c, id.hashCode(), intent(c), PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE)
                ?.let { am.cancel(it); it.cancel() }
        }
    }

    /** Programa la próxima ocurrencia de cada toma y aviso. Se vuelve a llamar tras cada alarma y al arrancar el móvil. */
    fun scheduleAll(c: Context) {
        val now = LocalDateTime.now()
        val start = now.toLocalDate()
        Store.meds.forEach { m ->
            m.times.forEach { t ->
                val d = generateSequence(start) { it.plusDays(1) }.take(8).firstOrNull {
                    (m.days.isEmpty() || it.dayOfWeek.value in m.days) && LocalDateTime.of(it, t).isAfter(now)
                }
                if (d != null) set(c, "m${m.id}$t", LocalDateTime.of(d, t), "Toca tu medicación", "${m.name} (${m.dose})", Store.key(d, m, t))
            }
        }
        Store.rems.forEach { r ->
            val t = r.time ?: return@forEach
            val d: LocalDate? = generateSequence(start) { it.plusDays(1) }.take(400).firstOrNull {
                Store.occurs(r, it) && !Store.isDone(r, it) && LocalDateTime.of(it, t).isAfter(now)
            }
            if (d != null) set(c, "r${r.id}", LocalDateTime.of(d, t), "Aviso", r.title, null)
        }
    }
}

class AlarmReceiver : BroadcastReceiver() {
    @SuppressLint("MissingPermission")
    override fun onReceive(c: Context, i: Intent) {
        Store.init(c)
        if (i.action == "TAKEN") {  // la persona ha pulsado «Ya la tomé»
            i.getStringExtra("k")?.let { Store.log[it] = "T"; Store.save() }
            NotificationManagerCompat.from(c).cancel(i.getIntExtra("n", 0))
            return
        }
        Alarms.channel(c)
        val n = (System.currentTimeMillis() % 100000).toInt()
        val key = i.getStringExtra("k")
        val open = PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val b = NotificationCompat.Builder(c, Alarms.CH)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(i.getStringExtra("t") ?: "Aviso")
            .setContentText(i.getStringExtra("b") ?: "")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true).setContentIntent(open)
        if (key != null) {
            val take = PendingIntent.getBroadcast(c, n, Intent(c, AlarmReceiver::class.java).setAction("TAKEN").putExtra("k", key).putExtra("n", n),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            b.addAction(0, "Ya la tomé", take)
        }
        if (NotificationManagerCompat.from(c).areNotificationsEnabled()) NotificationManagerCompat.from(c).notify(n, b.build())
        Alarms.scheduleAll(c)
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) { Store.init(c); Alarms.channel(c); Alarms.scheduleAll(c) }
}
