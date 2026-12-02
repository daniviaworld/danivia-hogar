package com.daniviaworld.hogar

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.util.Locale
import java.util.UUID

val ES: Locale = Locale("es", "ES")

val DIAS_LARGO = listOf("lunes", "martes", "miércoles", "jueves", "viernes", "sábado", "domingo")
val DIAS_CORTO = listOf("Lun", "Mar", "Mié", "Jue", "Vie", "Sáb", "Dom")
val DIAS_LETRA = listOf("L", "M", "X", "J", "V", "S", "D")

/** Repetición: tipo = "dia" | "sem" | "mes". dias: 0 = lunes ... 6 = domingo (solo "sem"). */
data class Rep(val tipo: String, val dias: List<Int> = emptyList())

data class Tarea(
    val id: String,
    val title: String = "",
    val prio: Int = 2,
    val who: String = "both",
    val due: String = "",
    val done: Boolean = false,
    val created: Long = 0L,
    val nota: String = "",
    val notaHecho: String = "",
    val hora: String = "",
    val autor: String = "",
    val aviso: Int? = null,
    val rep: Rep? = null,
    val hechas: Set<String> = emptySet(),
    val notasHechas: Map<String, String> = emptyMap()
)

/** Una tarea en un día concreto (las rutinas tienen una por día). */
data class Ocurrencia(val t: Tarea, val ds: String) {
    val done: Boolean
        get() = if (t.rep != null) ds in t.hechas else t.done
    val notaHecho: String
        get() = if (t.rep != null) t.notasHechas[ds].orEmpty() else t.notaHecho
}

fun hoy(): String = LocalDate.now().toString()

fun esFecha(ds: String): String = ds.split("-").reversed().joinToString("/")

fun cap(s: String): String = s.replaceFirstChar { it.uppercase() }

fun nuevoId(): String = UUID.randomUUID().toString().replace("-", "").take(13)

/** ¿La tarea toca el día ds (formato yyyy-MM-dd)? */
fun ocurre(t: Tarea, ds: String): Boolean {
    val r = t.rep ?: return t.due == ds
    if (ds.isEmpty() || t.due.isEmpty() || ds < t.due) return false
    val d = LocalDate.parse(ds)
    return when (r.tipo) {
        "dia" -> true
        "sem" -> (d.dayOfWeek.value - 1) in r.dias
        "mes" -> d.dayOfMonth == minOf(LocalDate.parse(t.due).dayOfMonth, d.lengthOfMonth())
        else -> false
    }
}

fun repTexto(r: Rep?): String {
    if (r == null) return ""
    if (r.tipo == "dia" || (r.tipo == "sem" && r.dias.size == 7)) return "Cada día"
    if (r.tipo == "mes") return "Cada mes"
    if (r.dias.size == 1) return "Cada " + DIAS_LARGO[r.dias[0]]
    val n = r.dias.map { DIAS_CORTO[it] }
    return n.dropLast(1).joinToString(", ") + " y " + n.last()
}

fun comparar(a: Ocurrencia, b: Ocurrencia): Int {
    if (a.done != b.done) return if (a.done) 1 else -1
    val ha = a.t.hora
    val hb = b.t.hora
    if (ha != hb) {
        if (ha.isEmpty()) return 1
        if (hb.isEmpty()) return -1
        return ha.compareTo(hb)
    }
    if (a.t.prio != b.t.prio) return a.t.prio.compareTo(b.t.prio)
    return a.t.created.compareTo(b.t.created)
}

fun ocurrenciasEn(tareas: List<Tarea>, ds: String): List<Ocurrencia> =
    tareas.filter { ocurre(it, ds) }.map { Ocurrencia(it, ds) }.sortedWith { a, b -> comparar(a, b) }

fun coincide(t: Tarea, persona: String): Boolean = when (persona) {
    "todos" -> true
    "both" -> t.who == "both"
    else -> t.who == persona || t.who == "both"
}

/* ---------- conversión de/hacia Firestore (mismos campos que la web) ---------- */

private fun verdadero(v: Any?): Boolean = v == true || (v is Number && v.toInt() != 0)

@Suppress("UNCHECKED_CAST")
fun tareaDesdeMapa(id: String, m: Map<String, Any?>): Tarea {
    val rm = m["rep"] as? Map<String, Any?>
    val rep = rm?.let { r ->
        Rep(
            tipo = (r["tipo"] as? String) ?: "dia",
            dias = (r["dias"] as? List<*>)?.mapNotNull { (it as? Number)?.toInt() } ?: emptyList()
        )
    }
    val hm = m["hechas"] as? Map<String, Any?>
    val nm = m["notasHechas"] as? Map<String, Any?>
    return Tarea(
        id = id,
        title = (m["title"] as? String) ?: "",
        prio = (m["prio"] as? Number)?.toInt() ?: 2,
        who = (m["who"] as? String) ?: "both",
        due = (m["due"] as? String) ?: "",
        done = m["done"] == true,
        created = (m["created"] as? Number)?.toLong() ?: 0L,
        nota = (m["nota"] as? String) ?: "",
        notaHecho = (m["notaHecho"] as? String) ?: "",
        hora = (m["hora"] as? String) ?: "",
        autor = (m["autor"] as? String) ?: "",
        aviso = (m["aviso"] as? Number)?.toInt(),
        rep = rep,
        hechas = hm?.filter { verdadero(it.value) }?.keys ?: emptySet(),
        notasHechas = nm?.mapNotNull { e -> (e.value as? String)?.let { e.key to it } }?.toMap() ?: emptyMap()
    )
}

fun Tarea.aMapa(): Map<String, Any> {
    val m = mutableMapOf<String, Any>(
        "title" to title,
        "prio" to prio,
        "who" to who,
        "due" to due,
        "done" to done,
        "created" to created
    )
    if (nota.isNotEmpty()) m["nota"] = nota
    if (rep == null && notaHecho.isNotEmpty()) m["notaHecho"] = notaHecho
    if (hora.isNotEmpty()) m["hora"] = hora
    if (autor.isNotEmpty()) m["autor"] = autor
    aviso?.let { m["aviso"] = it }
    rep?.let {
        m["rep"] = mapOf("tipo" to it.tipo, "dias" to it.dias)
        m["hechas"] = hechas.associateWith { true }
        if (notasHechas.isNotEmpty()) m["notasHechas"] = notasHechas
    }
    return m
}

/* ---------- JSON sencillo para la caché local (avisos sin conexión) ---------- */

fun aJson(x: Any?): Any? = when (x) {
    null -> JSONObject.NULL
    is Map<*, *> -> {
        val o = JSONObject()
        for ((k, v) in x) o.put(k.toString(), aJson(v))
        o
    }
    is Collection<*> -> {
        val a = JSONArray()
        for (v in x) a.put(aJson(v))
        a
    }
    else -> x
}

fun jsonAny(x: Any?): Any? = when (x) {
    is JSONObject -> {
        val r = mutableMapOf<String, Any?>()
        val ks = x.keys()
        while (ks.hasNext()) {
            val k = ks.next()
            r[k] = jsonAny(x.get(k))
        }
        r
    }
    is JSONArray -> (0 until x.length()).map { i -> jsonAny(x.get(i)) }
    JSONObject.NULL -> null
    else -> x
}
