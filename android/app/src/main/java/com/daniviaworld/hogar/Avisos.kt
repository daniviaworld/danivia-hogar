package com.daniviaworld.hogar

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.util.concurrent.TimeUnit

/** Avisos: alarmas del propio móvil (suenan aunque la app esté cerrada). */
object Avisos {
    const val CANAL = "avisos"

    fun crearCanal(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CANAL) == null) {
            val ch = NotificationChannel(CANAL, "Avisos de tareas", NotificationManager.IMPORTANCE_HIGH)
            ch.description = "Avisos con sonido a la hora de tus tareas"
            nm.createNotificationChannel(ch)
        }
    }

    /** Cada 15 minutos (mínimo de Android) baja las tareas de Firebase y reprograma los avisos. */
    fun encolarSync(ctx: Context) {
        val req = PeriodicWorkRequestBuilder<SyncWorker>(15, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(ctx.applicationContext)
            .enqueueUniquePeriodicWork("sync_hogar", ExistingPeriodicWorkPolicy.KEEP, req)
    }

    private fun instante(ds: String, hora: String): Long =
        LocalDateTime.of(LocalDate.parse(ds), LocalTime.parse(hora))
            .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    /** Próximo día en que hay que avisar de esta tarea: (fecha, momento del aviso en ms). */
    private fun proximo(ctx: Context, t: Tarea, ahora: Long): Pair<String, Long>? {
        val aviso = t.aviso ?: return null
        val notificados = Prefs.avisados(ctx)
        var d = LocalDate.now()
        for (i in 0..400) {
            val ds = d.toString()
            d = d.plusDays(1)
            if (!ocurre(t, ds)) continue
            if (Ocurrencia(t, ds).done) continue
            if ("${t.id}|$ds" in notificados) continue
            val evento = instante(ds, t.hora)
            val aviar = evento - aviso * 60_000L
            if (aviar > ahora) return Pair(ds, aviar)
            if (ahora <= evento + 3 * 3_600_000L) return Pair(ds, ahora + 3_000L)
        }
        return null
    }

    private fun pendiente(c: Context, id: String, ds: String, posp: Boolean, flag: Int): PendingIntent? {
        val tipo = if (posp) "p" else "a"
        val i = Intent(c, AlarmReceiver::class.java)
        i.data = Uri.parse("hogar://alarma/$tipo/$id")
        i.putExtra("id", id)
        i.putExtra("ds", ds)
        i.putExtra("posp", posp)
        return PendingIntent.getBroadcast(c, (id + tipo).hashCode(), i, flag or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun poner(c: Context, am: AlarmManager, id: String, ds: String, cuando: Long, posp: Boolean) {
        val p = pendiente(c, id, ds, posp, PendingIntent.FLAG_UPDATE_CURRENT) ?: return
        try {
            if (Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cuando, p)
            } else {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cuando, p)
            }
        } catch (e: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cuando, p)
        }
    }

    private fun cancelar(c: Context, am: AlarmManager, id: String) {
        val p = pendiente(c, id, "", false, PendingIntent.FLAG_NO_CREATE)
        if (p != null) {
            am.cancel(p)
            p.cancel()
        }
    }

    /** Programa un aviso por tarea (el siguiente que toque) y cancela los que ya no valen. */
    fun programar(ctx: Context, tareas: List<Tarea>) {
        val c = ctx.applicationContext
        val am = c.getSystemService(AlarmManager::class.java)
        val ahora = System.currentTimeMillis()
        val disp = Prefs.dispositivo(c)
        val nuevos = HashSet<String>()
        for (t in tareas) {
            if (t.aviso == null || t.hora.isEmpty()) continue
            if (disp != "todos" && t.who != "both" && t.who != disp) continue
            val p = try {
                proximo(c, t, ahora)
            } catch (e: Exception) {
                null
            }
            if (p == null) continue
            poner(c, am, t.id, p.first, p.second, false)
            nuevos.add(t.id)
        }
        for (id in Prefs.alarmas(c)) {
            if (id !in nuevos) cancelar(c, am, id)
        }
        Prefs.setAlarmas(c, nuevos)
    }

    fun posponer(ctx: Context, id: String, ds: String) {
        val c = ctx.applicationContext
        val am = c.getSystemService(AlarmManager::class.java)
        poner(c, am, id, ds, System.currentTimeMillis() + 10 * 60_000L, true)
    }

    private fun accion(c: Context, act: String, id: String, ds: String, nid: Int): PendingIntent {
        val i = Intent(c, ActionReceiver::class.java)
        i.action = "com.daniviaworld.hogar.$act"
        i.putExtra("id", id)
        i.putExtra("ds", ds)
        i.putExtra("nid", nid)
        return PendingIntent.getBroadcast(
            c, (act + id + ds).hashCode(), i,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun mostrar(c: Context, t: Tarea, ds: String, posp: Boolean) {
        crearCanal(c)
        val aviso = t.aviso ?: 0
        val texto = when {
            posp -> "Recordatorio · ${t.hora}"
            aviso == 0 -> "Es ahora · ${t.hora}"
            aviso == 60 -> "En 1 hora · ${t.hora}"
            else -> "En $aviso min · ${t.hora}"
        }
        val nid = (t.id + ds).hashCode()
        val abrir = PendingIntent.getActivity(
            c, nid,
            Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val n = NotificationCompat.Builder(c, CANAL)
            .setSmallIcon(R.drawable.ic_notif)
            .setContentTitle(t.title)
            .setContentText(texto)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(abrir)
            .addAction(0, "Hecha", accion(c, "HECHA", t.id, ds, nid))
            .addAction(0, "Posponer 10 min", accion(c, "POSPONER", t.id, ds, nid))
            .build()
        try {
            NotificationManagerCompat.from(c).notify(nid, n)
        } catch (e: SecurityException) {
            // sin permiso de notificaciones
        }
    }
}

/** Aviso cuando la otra persona añade una tarea nueva. */
object Nuevas {
    const val CANAL = "nuevas"

    private fun crearCanal(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CANAL) == null) {
            val ch = NotificationChannel(CANAL, "Tareas nuevas", NotificationManager.IMPORTANCE_HIGH)
            ch.description = "Aviso cuando se añade una tarea nueva"
            nm.createNotificationChannel(ch)
        }
    }

    fun revisar(ctx: Context, lista: List<Tarea>) {
        val c = ctx.applicationContext
        val ids = lista.map { it.id }.toSet()
        if (!Prefs.vistasListo(c)) {
            // Primera vez en este móvil: se anotan las que ya existen, sin avisar.
            Prefs.setVistas(c, ids)
            return
        }
        val vistas = Prefs.vistas(c)
        val yo = Repo.auth.currentUser?.email.orEmpty()
        val disp = Prefs.dispositivo(c)
        val limite = System.currentTimeMillis() - 2 * 86_400_000L
        val nuevas = lista.filter {
            it.id !in vistas &&
                it.created >= limite &&
                (yo.isEmpty() || !it.autor.equals(yo, ignoreCase = true)) &&
                (disp == "todos" || it.who == "both" || it.who == disp)
        }
        Prefs.setVistas(c, vistas + ids)
        if (nuevas.isEmpty()) return
        if (nuevas.size > 3) {
            poner(c, "${nuevas.size} tareas nuevas", "Abre la app para verlas", "resumen")
        } else {
            for (t in nuevas) poner(c, "Nueva tarea: ${t.title}", detalle(t), t.id)
        }
    }

    private fun detalle(t: Tarea): String {
        val partes = ArrayList<String>()
        if (t.rep != null) partes.add(repTexto(t.rep)) else if (t.due.isNotEmpty()) partes.add(etiquetaFecha(t.due))
        if (t.hora.isNotEmpty()) partes.add(t.hora)
        partes.add("Prioridad " + nombrePrio(t.prio).lowercase())
        return partes.joinToString(" · ")
    }

    private fun poner(c: Context, titulo: String, texto: String, clave: String) {
        crearCanal(c)
        val nid = ("nueva" + clave).hashCode()
        val abrir = PendingIntent.getActivity(
            c, nid,
            Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val n = NotificationCompat.Builder(c, CANAL)
            .setSmallIcon(R.drawable.ic_notif)
            .setContentTitle(titulo)
            .setContentText(texto)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setAutoCancel(true)
            .setContentIntent(abrir)
            .build()
        try {
            NotificationManagerCompat.from(c).notify(nid, n)
        } catch (e: SecurityException) {
            // sin permiso de notificaciones
        }
    }
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val id = intent.getStringExtra("id") ?: return
        val ds = intent.getStringExtra("ds") ?: return
        val posp = intent.getBooleanExtra("posp", false)
        val tareas = Cache.cargar(ctx)
        val t = tareas.find { it.id == id }
        if (t != null && !Ocurrencia(t, ds).done) {
            Avisos.mostrar(ctx, t, ds, posp)
            if (!posp) Prefs.addAvisado(ctx, "$id|$ds")
        }
        Avisos.programar(ctx, tareas)
    }
}

class ActionReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val id = intent.getStringExtra("id") ?: return
        val ds = intent.getStringExtra("ds") ?: return
        val nid = intent.getIntExtra("nid", 0)
        NotificationManagerCompat.from(ctx).cancel(nid)
        val tareas = Cache.cargar(ctx)
        val t = tareas.find { it.id == id } ?: return
        if (intent.action?.endsWith("HECHA") == true) {
            Repo.marcar(t, ds)
            val nueva = if (t.rep != null) t.copy(hechas = t.hechas + ds) else t.copy(done = true)
            val lista = tareas.map { if (it.id == id) nueva else it }
            Cache.guardar(ctx, lista)
            Avisos.programar(ctx, lista)
        } else {
            Avisos.posponer(ctx, id, ds)
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        Avisos.programar(ctx, Cache.cargar(ctx))
        Avisos.encolarSync(ctx)
    }
}

class SyncWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        if (Repo.auth.currentUser == null) return Result.success()
        return try {
            val snap = FirebaseFirestore.getInstance().collection("tareas").get().await()
            val lista = snap.documents.map { d -> tareaDesdeMapa(d.id, d.data ?: emptyMap()) }
            Nuevas.revisar(applicationContext, lista)
            Cache.guardar(applicationContext, lista)
            Avisos.programar(applicationContext, lista)
            Result.success()
        } catch (e: Exception) {
            Result.retry()
        }
    }
}
