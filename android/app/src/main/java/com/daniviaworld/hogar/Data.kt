package com.daniviaworld.hogar

import android.content.Context
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FieldPath
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import org.json.JSONArray
import org.json.JSONObject

/** Ajustes sencillos de este móvil (tema, de quién avisa, caché de tareas). */
object Prefs {
    private fun sp(ctx: Context) =
        ctx.applicationContext.getSharedPreferences("hogar", Context.MODE_PRIVATE)

    fun tema(ctx: Context): String = sp(ctx).getString("tema", "claro") ?: "claro"
    fun setTema(ctx: Context, v: String) = sp(ctx).edit().putString("tema", v).apply()

    fun dispositivo(ctx: Context): String = sp(ctx).getString("dispositivo", "todos") ?: "todos"
    fun setDispositivo(ctx: Context, v: String) = sp(ctx).edit().putString("dispositivo", v).apply()

    fun cache(ctx: Context): String? = sp(ctx).getString("cache", null)
    fun setCache(ctx: Context, v: String) = sp(ctx).edit().putString("cache", v).apply()

    /** Tareas que este móvil ya conoce (para avisar solo de las nuevas). */
    fun vistasListo(ctx: Context): Boolean = sp(ctx).contains("vistas")
    fun vistas(ctx: Context): Set<String> =
        HashSet(sp(ctx).getStringSet("vistas", emptySet()) ?: emptySet())
    fun setVistas(ctx: Context, v: Set<String>) = sp(ctx).edit().putStringSet("vistas", HashSet(v)).apply()
    fun limpiarVistas(ctx: Context) = sp(ctx).edit().remove("vistas").apply()

    fun alarmas(ctx: Context): Set<String> =
        HashSet(sp(ctx).getStringSet("alarmas", emptySet()) ?: emptySet())

    fun setAlarmas(ctx: Context, v: Set<String>) = sp(ctx).edit().putStringSet("alarmas", HashSet(v)).apply()

    fun avisados(ctx: Context): Set<String> =
        HashSet(sp(ctx).getStringSet("avisados", emptySet()) ?: emptySet())

    /** Marca "id|fecha" como ya avisado y olvida los de hace más de 7 días. */
    fun addAvisado(ctx: Context, clave: String) {
        val limite = java.time.LocalDate.now().minusDays(7).toString()
        val nuevo = HashSet(avisados(ctx))
        nuevo.add(clave)
        val podado = nuevo.filter { it.substringAfterLast('|', "9999-99-99") >= limite }.toHashSet()
        sp(ctx).edit().putStringSet("avisados", podado).apply()
    }
}

/** Copia local de las tareas: sirve para programar avisos sin abrir la app. */
object Cache {
    fun guardar(ctx: Context, lista: List<Tarea>) {
        val arr = JSONArray()
        for (t in lista) {
            val o = JSONObject()
            o.put("id", t.id)
            o.put("m", aJson(t.aMapa()))
            arr.put(o)
        }
        Prefs.setCache(ctx, arr.toString())
    }

    @Suppress("UNCHECKED_CAST")
    fun cargar(ctx: Context): List<Tarea> {
        val s = Prefs.cache(ctx) ?: return emptyList()
        return try {
            val arr = JSONArray(s)
            val res = ArrayList<Tarea>()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val m = jsonAny(o.get("m")) as Map<String, Any?>
                res.add(tareaDesdeMapa(o.getString("id"), m))
            }
            res
        } catch (e: Exception) {
            emptyList()
        }
    }
}

/** Acceso a Firebase: mismas colecciones que la versión web. */
object Repo {
    private val db: FirebaseFirestore
        get() = FirebaseFirestore.getInstance()
    val auth: FirebaseAuth
        get() = FirebaseAuth.getInstance()

    fun authFlow(): Flow<FirebaseUser?> = callbackFlow {
        val l = FirebaseAuth.AuthStateListener { trySend(it.currentUser) }
        auth.addAuthStateListener(l)
        awaitClose { auth.removeAuthStateListener(l) }
    }

    fun tareasFlow(): Flow<List<Tarea>> = callbackFlow {
        val reg = db.collection("tareas").addSnapshotListener { snap, err ->
            if (err != null) {
                close(err)
            } else if (snap != null) {
                if (snap.isEmpty && snap.metadata.isFromCache) return@addSnapshotListener
                trySend(snap.documents.map { d -> tareaDesdeMapa(d.id, d.data ?: emptyMap()) })
            }
        }
        awaitClose { reg.remove() }
    }

    @Suppress("UNCHECKED_CAST")
    fun nombresFlow(): Flow<Pair<String, String>> = callbackFlow {
        val reg = db.collection("ajustes").document("hogar").addSnapshotListener { snap, err ->
            if (err != null) {
                close(err)
            } else {
                val n = snap?.data?.get("names") as? Map<String, Any?>
                val a = n?.get("a") as? String
                val b = n?.get("b") as? String
                if (!a.isNullOrBlank() && !b.isNullOrBlank()) trySend(a to b)
            }
        }
        awaitClose { reg.remove() }
    }

    fun guardar(t: Tarea) {
        db.collection("tareas").document(t.id).set(t.aMapa())
    }

    fun borrar(ids: List<String>) {
        for (grupo in ids.chunked(400)) {
            val lote = db.batch()
            for (id in grupo) lote.delete(db.collection("tareas").document(id))
            lote.commit()
        }
    }

    fun guardarNombres(a: String, b: String) {
        db.collection("ajustes").document("hogar").set(mapOf("names" to mapOf("a" to a, "b" to b)))
    }

    /** Marca o desmarca como hecha (en rutinas, solo el día ds). */
    fun marcar(t: Tarea, ds: String) {
        val ref = db.collection("tareas").document(t.id)
        if (t.rep != null) {
            if (ds in t.hechas) {
                ref.update(
                    FieldPath.of("hechas", ds), FieldValue.delete(),
                    FieldPath.of("notasHechas", ds), FieldValue.delete()
                )
            } else {
                ref.update(FieldPath.of("hechas", ds), true)
            }
        } else {
            if (t.done) ref.update("done", false, "notaHecho", FieldValue.delete())
            else ref.update("done", true)
        }
    }

    fun guardarNotaHecho(t: Tarea, ds: String, texto: String) {
        val ref = db.collection("tareas").document(t.id)
        val txt = texto.trim()
        if (t.rep != null) {
            ref.update(FieldPath.of("notasHechas", ds), if (txt.isEmpty()) FieldValue.delete() else txt)
        } else {
            ref.update("notaHecho", if (txt.isEmpty()) FieldValue.delete() else txt)
        }
    }
}
