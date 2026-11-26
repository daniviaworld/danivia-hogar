package com.daniviaworld.hogar

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class Novedad(val version: String, val url: String, val notas: String)

/** Autoactualización desde GitHub Releases (daniviaworld/danivia-hogar). */
object Updater {
    private const val API = "https://api.github.com/repos/daniviaworld/danivia-hogar/releases/latest"

    private fun partes(v: String): List<Int> =
        v.trim().removePrefix("v").split(".").map { it.toIntOrNull() ?: 0 }

    private fun esMayor(a: String, b: String): Boolean {
        val x = partes(a)
        val y = partes(b)
        for (i in 0 until maxOf(x.size, y.size)) {
            val p = x.getOrElse(i) { 0 }
            val q = y.getOrElse(i) { 0 }
            if (p != q) return p > q
        }
        return false
    }

    /** Devuelve la novedad si hay una versión más nueva; null si no. */
    suspend fun buscar(): Novedad? = withContext(Dispatchers.IO) {
        try {
            val c = URL(API).openConnection() as HttpURLConnection
            c.connectTimeout = 10_000
            c.readTimeout = 15_000
            c.setRequestProperty("Accept", "application/vnd.github+json")
            if (c.responseCode != 200) return@withContext null
            val o = JSONObject(c.inputStream.bufferedReader().readText())
            val tag = o.optString("tag_name").removePrefix("v")
            if (!esMayor(tag, BuildConfig.VERSION_NAME)) return@withContext null
            val assets = o.optJSONArray("assets") ?: return@withContext null
            for (i in 0 until assets.length()) {
                val a = assets.getJSONObject(i)
                if (a.optString("name").endsWith(".apk")) {
                    return@withContext Novedad(tag, a.getString("browser_download_url"), o.optString("body"))
                }
            }
            null
        } catch (e: Exception) {
            null
        }
    }

    suspend fun descargar(ctx: Context, n: Novedad): File? = withContext(Dispatchers.IO) {
        try {
            val dir = File(ctx.cacheDir, "updates")
            dir.mkdirs()
            val f = File(dir, "danivia-hogar.apk")
            if (f.exists()) f.delete()
            val c = URL(n.url).openConnection() as HttpURLConnection
            c.instanceFollowRedirects = true
            c.connectTimeout = 15_000
            c.readTimeout = 60_000
            c.inputStream.use { i -> f.outputStream().use { o -> i.copyTo(o) } }
            f
        } catch (e: Exception) {
            null
        }
    }

    fun puedeInstalar(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < 26 || ctx.packageManager.canRequestPackageInstalls()

    fun pedirPermiso(ctx: Context) {
        val i = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}"))
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ctx.startActivity(i)
    }

    fun instalar(ctx: Context, f: File) {
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", f)
        val i = Intent(Intent.ACTION_VIEW)
        i.setDataAndType(uri, "application/vnd.android.package-archive")
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        ctx.startActivity(i)
    }
}
