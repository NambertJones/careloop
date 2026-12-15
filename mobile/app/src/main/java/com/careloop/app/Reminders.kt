package com.careloop.app

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.careloop.core.Plan
import com.careloop.core.Slot
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.concurrent.TimeUnit

private const val REMIND = "remind"
private const val CHECK = "check"
private const val TAKEN = "taken"
private const val MISSED_AFTER_MIN = 60L

object Reminders {
    fun createChannels(c: Context) {
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("dose", "Dose reminders", NotificationManager.IMPORTANCE_HIGH).apply { enableVibration(true) })
        nm.createNotificationChannel(NotificationChannel("missed", "Missed doses", NotificationManager.IMPORTANCE_HIGH))
    }

    /** Sets the next alarm for every time of day in every plan on this phone. Safe to call again at any point. */
    fun scheduleAll(c: Context) = Store.get(c).data.value.plans.filterNot { it.caregiver }.forEach { p -> Slot.entries.forEach { scheduleNext(c, p, it) } }

    fun scheduleNext(c: Context, plan: PatientPlan, slot: Slot) {
        val now = LocalDateTime.now()
        val today = now.toLocalDate()
        val last = plan.startDay.plusDays((plan.rx.medicines.maxOfOrNull { it.days ?: 3650 } ?: 0).toLong())
        val first = if (now.isBefore(today.atTime(slot.hour, 0))) today else today.plusDays(1)
        if (first.isAfter(last) || plan.due(first, slot).isEmpty()) return
        alarm(c, first.atTime(slot.hour, 0), intent(c, REMIND, plan.id, first, slot))
    }

    fun cancel(c: Context, plan: PatientPlan) = Slot.entries.forEach { s ->
        listOf(REMIND, CHECK).forEach { c.getSystemService(AlarmManager::class.java).cancel(intent(c, it, plan.id, LocalDate.now(), s)) }
    }

    /** Rings now for the nearest time of day, and checks for a missed dose after one minute. For demos. */
    fun demo(c: Context, plan: PatientPlan) {
        val today = LocalDate.now()
        val slot = Slot.entries.filter { plan.due(today, it).isNotEmpty() }.minByOrNull { kotlin.math.abs(it.hour - LocalDateTime.now().hour) } ?: return
        notifyDose(c, plan, today, slot)
        alarm(c, LocalDateTime.now().plusMinutes(1), intent(c, CHECK, plan.id, today, slot))
    }

    private fun alarm(c: Context, at: LocalDateTime, pi: PendingIntent) {
        val am = c.getSystemService(AlarmManager::class.java)
        val millis = at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pi)
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pi)
    }

    // One alarm per plan, time of day and action; the data URI keeps them apart.
    private fun intent(c: Context, action: String, plan: String, day: LocalDate, slot: Slot): PendingIntent = PendingIntent.getBroadcast(
        c, 0,
        Intent(c, ReminderReceiver::class.java).setAction(action).setData(android.net.Uri.parse("careloop:$plan/$slot"))
            .putExtra("plan", plan).putExtra("day", day.toString()).putExtra("slot", slot.name),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    private fun noteId(plan: String, slot: Slot) = (plan + slot.name).hashCode()

    fun onRemind(c: Context, plan: PatientPlan, day: LocalDate, slot: Slot) {
        if (pending(plan, day, slot).isNotEmpty()) {
            notifyDose(c, plan, day, slot)
            alarm(c, LocalDateTime.now().plusMinutes(MISSED_AFTER_MIN), intent(c, CHECK, plan.id, day, slot))
        }
        scheduleNext(c, plan, slot)
    }

    private fun pending(plan: PatientPlan, day: LocalDate, slot: Slot) =
        plan.due(day, slot).filter { plan.doses[doseKey(it.id, day, slot)] == null }

    private fun notifyDose(c: Context, plan: PatientPlan, day: LocalDate, slot: Slot) {
        val meds = pending(plan, day, slot).ifEmpty { return }
        val l = plan.rx.lang
        val body = meds.joinToString("\n") { m -> "${m.name} ${m.strength}: ${Plan.amount(m.doses.getValue(slot), m.form, l)}" + (m.food?.let { ", " + Plan.food(it, l) } ?: "") }
        show(c, noteId(plan.id, slot), NotificationCompat.Builder(c, "dose")
            .setContentTitle(Words(l).timeFor(Plan.slot(slot, l))).setContentText(body).setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setCategory(NotificationCompat.CATEGORY_ALARM).setContentIntent(openPlan(c, plan.id))
            .addAction(0, Words(l).taken, intent(c, TAKEN, plan.id, day, slot)))
    }

    fun onCheck(c: Context, plan: PatientPlan, day: LocalDate, slot: Slot) {
        val missed = pending(plan, day, slot)
        if (missed.isEmpty()) return
        missed.forEach { record(c, plan.id, it.id, day, slot, "missed") }
        val l = plan.rx.lang
        show(c, noteId(plan.id, slot), NotificationCompat.Builder(c, "missed")
            .setContentTitle(Words(l).missedTitle).setContentText(missed.joinToString { it.name }).setContentIntent(openPlan(c, plan.id)))
    }

    fun onTaken(c: Context, plan: PatientPlan, day: LocalDate, slot: Slot) {
        plan.due(day, slot).forEach { record(c, plan.id, it.id, day, slot, "taken") }
        NotificationManagerCompat.from(c).cancel(noteId(plan.id, slot))
    }

    /** Saves on the phone first, then sends to the caregiver and doctor when there is a connection. */
    fun record(c: Context, planId: String, medicineId: String, day: LocalDate, slot: Slot, status: String) {
        val store = Store.get(c)
        store.updatePlan(planId) { it.copy(doses = it.doses + (doseKey(medicineId, day, slot) to status)) }
        if (store.plan(planId)?.session.isNullOrEmpty()) return
        WorkManager.getInstance(c).enqueue(OneTimeWorkRequestBuilder<SendEventWork>()
            .setInputData(workDataOf("plan" to planId, "item" to medicineId, "slot" to slotKey(day, slot), "status" to status))
            .setConstraints(Constraints(requiredNetworkType = NetworkType.CONNECTED))
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS).build())
    }

    fun openPlan(c: Context, plan: String): PendingIntent = PendingIntent.getActivity(c, plan.hashCode(),
        Intent(c, MainActivity::class.java).putExtra("plan", plan), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    fun show(c: Context, id: Int, b: NotificationCompat.Builder) {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(c, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        NotificationManagerCompat.from(c).notify(id, b.setSmallIcon(R.drawable.ic_notify).setColor(0xFFFFC400.toInt())
            .setPriority(NotificationCompat.PRIORITY_MAX).setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setAutoCancel(true).build())
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val plan = Store.get(c).plan(i.getStringExtra("plan") ?: return) ?: return
        val day = LocalDate.parse(i.getStringExtra("day") ?: return)
        val slot = Slot.valueOf(i.getStringExtra("slot") ?: return)
        when (i.action) {
            REMIND -> Reminders.onRemind(c, plan, day, slot)
            CHECK -> Reminders.onCheck(c, plan, day, slot)
            TAKEN -> Reminders.onTaken(c, plan, day, slot)
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        if (i.action == Intent.ACTION_BOOT_COMPLETED) Reminders.scheduleAll(c)
    }
}

class SendEventWork(c: Context, p: WorkerParameters) : CoroutineWorker(c, p) {
    override suspend fun doWork(): Result {
        val plan = Store.get(applicationContext).plan(inputData.getString("plan") ?: return Result.failure()) ?: return Result.failure()
        return try {
            Api.record(plan, inputData.getString("item")!!, inputData.getString("status")!!, inputData.getString("slot")!!)
            Result.success()
        } catch (e: ApiException) {
            // Expired or signed-out links will never succeed; anything else is worth another try.
            if (e.status in 400..499 || runAttemptCount > 8) Result.failure() else Result.retry()
        }
    }
}

/** Checks the patient's doses for caregivers. Android allows this at most every 15 minutes in the background. */
class CaregiverWork(c: Context, p: WorkerParameters) : CoroutineWorker(c, p) {
    override suspend fun doWork(): Result {
        val store = Store.get(applicationContext)
        store.data.value.plans.filter { it.caregiver }.forEach { plan -> runCatching { refresh(applicationContext, plan) } }
        return Result.success()
    }

    companion object {
        suspend fun refresh(c: Context, plan: PatientPlan) {
            val events = Api.events(plan)
            val known = plan.events.map { it.item + it.slot + it.status }.toSet()
            val missed = events.filter { it.role == "patient" && it.status == "missed" && it.item + it.slot + it.status !in known }
            Store.get(c).updatePlan(plan.id) { it.copy(events = events) }
            if (missed.isEmpty()) return
            val w = Words(plan.rx.lang)
            val names = missed.mapNotNull { e -> plan.rx.medicines.firstOrNull { it.id == e.item }?.name }.distinct().joinToString()
            Reminders.show(c, plan.id.hashCode(), NotificationCompat.Builder(c, "missed").setContentTitle(w.patientMissed(plan.rx.patient))
                .setContentText(names).setContentIntent(Reminders.openPlan(c, plan.id)))
        }

        fun schedule(c: Context) {
            WorkManager.getInstance(c).enqueueUniquePeriodicWork("caregiver", ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<CaregiverWork>(15, TimeUnit.MINUTES).setConstraints(Constraints(requiredNetworkType = NetworkType.CONNECTED)).build())
        }
    }
}
