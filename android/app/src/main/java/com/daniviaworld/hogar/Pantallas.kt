package com.daniviaworld.hogar

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter

data class EditorEstado(val tarea: Tarea?, val fecha: String = "")

private val FMT_DIA_MES = DateTimeFormatter.ofPattern("d MMM", ES)
private val FMT_MES_ANIO = DateTimeFormatter.ofPattern("LLLL yyyy", ES)

/** Botón de selección con tamaño fijo: el texto nunca se parte ni se sale. */
@Composable
fun Opcion(
    texto: String,
    elegido: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = MaterialTheme.colorScheme
    val forma = RoundedCornerShape(10.dp)
    Box(
        modifier
            .height(42.dp)
            .clip(forma)
            .background(if (elegido) c.primaryContainer else Color.Transparent)
            .border(1.dp, if (elegido) c.primary else c.outline, forma)
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            texto,
            fontSize = 13.sp,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            fontWeight = if (elegido) FontWeight.SemiBold else FontWeight.Medium,
            color = if (elegido) c.onPrimaryContainer else c.onSurface
        )
    }
}

/** Fila de opciones todas del mismo ancho, ocupando el ancho disponible. */
@Composable
fun FilaOpciones(opciones: List<Pair<String, String>>, actual: String, onElegir: (String) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for ((valor, texto) in opciones) {
            Opcion(texto, valor == actual, { onElegir(valor) }, Modifier.weight(1f))
        }
    }
}

fun etiquetaFecha(ds: String): String {
    if (ds.isEmpty()) return ""
    val d = LocalDate.parse(ds)
    val h = LocalDate.now()
    return when (d) {
        h -> "Hoy"
        h.plusDays(1) -> "Mañana"
        h.minusDays(1) -> "Ayer"
        else -> d.format(FMT_DIA_MES)
    }
}

fun nombreDe(who: String, nombres: Pair<String, String>): String = when (who) {
    "a" -> nombres.first
    "b" -> nombres.second
    else -> "Los dos"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Principal(oscuro: Boolean, onTema: (Boolean) -> Unit, onNovedad: (Novedad) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val snack = remember { SnackbarHostState() }

    var tareas by remember { mutableStateOf(Cache.cargar(ctx)) }
    var nombres by remember { mutableStateOf("Javier" to "Laury") }
    var persona by remember { mutableStateOf("todos") }
    var pestana by remember { mutableIntStateOf(0) }
    var editor by remember { mutableStateOf<EditorEstado?>(null) }
    var nota by remember { mutableStateOf<Ocurrencia?>(null) }
    var ajustes by remember { mutableStateOf(false) }
    var sinConexion by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        try {
            Repo.tareasFlow().collect { l ->
                sinConexion = false
                Nuevas.revisar(ctx, l)
                tareas = l
                Cache.guardar(ctx, l)
                Avisos.programar(ctx, l)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            sinConexion = true
        }
    }
    LaunchedEffect(Unit) {
        try {
            Repo.nombresFlow().collect { nombres = it }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // se quedan los nombres por defecto
        }
    }

    val visibles = tareas.filter { coincide(it, persona) }

    fun marcar(o: Ocurrencia) {
        val estabaHecha = o.done
        Repo.marcar(o.t, o.ds)
        if (!estabaHecha) {
            scope.launch {
                snack.currentSnackbarData?.dismiss()
                val r = snack.showSnackbar("Hecha", "Añadir observación", duration = SnackbarDuration.Short)
                if (r == SnackbarResult.ActionPerformed) nota = o
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snack) },
        topBar = {
            Column(
                Modifier
                    .background(MaterialTheme.colorScheme.background)
                    .statusBarsPadding()
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 4.dp, top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Image(painterResource(R.drawable.ic_logo), null, Modifier.size(34.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(
                        "Danivia Hogar",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { onTema(!oscuro) }) {
                        Icon(
                            if (oscuro) Icons.Filled.LightMode else Icons.Filled.DarkMode,
                            contentDescription = "Cambiar tema"
                        )
                    }
                    IconButton(onClick = { ajustes = true }) {
                        Icon(Icons.Filled.Settings, contentDescription = "Ajustes")
                    }
                }
                Box(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                    FilaOpciones(
                        listOf("todos" to "Todos", "a" to nombres.first, "b" to nombres.second),
                        persona
                    ) { persona = it }
                }
                if (sinConexion) {
                    Text(
                        "Sin conexión con la base de datos. Se muestran los datos guardados.",
                        color = MaterialTheme.colorScheme.error,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }
            }
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = pestana == 0,
                    onClick = { pestana = 0 },
                    icon = { Icon(Icons.Filled.CheckCircle, null) },
                    label = { Text("Tareas") }
                )
                NavigationBarItem(
                    selected = pestana == 1,
                    onClick = { pestana = 1 },
                    icon = { Icon(Icons.Filled.CalendarMonth, null) },
                    label = { Text("Calendario") }
                )
            }
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { editor = EditorEstado(null) },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ) { Icon(Icons.Filled.Add, contentDescription = "Nueva tarea") }
        }
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            if (pestana == 0) {
                PantallaTareas(
                    lista = visibles,
                    nombres = nombres,
                    onMarcar = { marcar(it) },
                    onAbrir = { editor = EditorEstado(it) }
                )
            } else {
                PantallaCalendario(
                    lista = visibles,
                    nombres = nombres,
                    onMarcar = { marcar(it) },
                    onAbrir = { editor = EditorEstado(it) },
                    onNueva = { ds -> editor = EditorEstado(null, ds) }
                )
            }
        }
    }

    editor?.let { e -> EditorSheet(e, nombres) { editor = null } }
    nota?.let { o -> NotaDialog(o) { nota = null } }
    if (ajustes) {
        AjustesSheet(
            nombres = nombres,
            oscuro = oscuro,
            onTema = onTema,
            tareas = tareas,
            onNovedad = onNovedad,
            onCerrar = { ajustes = false }
        )
    }
}

/* ------------------------------ TAREAS ------------------------------ */

@Composable
fun PantallaTareas(
    lista: List<Tarea>,
    nombres: Pair<String, String>,
    onMarcar: (Ocurrencia) -> Unit,
    onAbrir: (Tarea) -> Unit
) {
    val h = hoy()
    var tab by remember { mutableIntStateOf(0) }

    val deHoy = lista.filter { it.rep != null && ocurre(it, h) }.map { Ocurrencia(it, h) }
    val unicas = lista.filter { it.rep == null }.map { Ocurrencia(it, it.due) }
    val todas = deHoy + unicas
    val pend = todas.filter { !it.done }
    val hechas = todas.filter { it.done }
    val rutinas = lista.filter { it.rep != null }.sortedBy { it.title.lowercase() }
    val frac = if (todas.isEmpty()) 0f else hechas.size.toFloat() / todas.size

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
        Text(
            if (todas.isEmpty()) "Sin tareas por ahora" else "${hechas.size} de ${todas.size} hechas",
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(top = 4.dp)
        )
        LinearProgressIndicator(
            progress = { frac },
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp).height(6.dp).clip(RoundedCornerShape(3.dp))
        )
        Box(Modifier.padding(bottom = 8.dp)) {
            FilaOpciones(
                listOf(
                    "0" to "Pendientes ${pend.size}",
                    "1" to "Hechas ${hechas.size}",
                    "2" to "Rutinas ${rutinas.size}"
                ),
                tab.toString()
            ) { tab = it.toInt() }
        }

        when (tab) {
            0, 1 -> {
                val fuente = if (tab == 0) pend else hechas
                if (fuente.isEmpty()) {
                    Vacio(if (tab == 0) "¡Todo al día! No hay tareas pendientes." else "Aún no hay tareas hechas.")
                } else {
                    for (p in 1..3) {
                        val grupo = fuente.filter { it.t.prio == p }.sortedWith { a, b -> comparar(a, b) }
                        if (grupo.isEmpty()) continue
                        Text(
                            "${nombrePrio(p)} · ${grupo.size}",
                            color = colorPrio(p),
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(top = 10.dp, bottom = 4.dp)
                        )
                        for (o in grupo) {
                            FilaTarea(o, nombres, onMarcar, onAbrir)
                            Spacer(Modifier.height(6.dp))
                        }
                    }
                }
            }
            else -> {
                if (rutinas.isEmpty()) {
                    Vacio("Aquí aparecen las tareas que se repiten solas (por ejemplo, bañar a las niñas miércoles y domingos).")
                } else {
                    for (t in rutinas) {
                        FilaRutina(t, nombres, onAbrir)
                        Spacer(Modifier.height(6.dp))
                    }
                }
            }
        }
        Spacer(Modifier.height(90.dp))
    }
}

@Composable
private fun Vacio(texto: String) {
    Text(
        texto,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(vertical = 40.dp, horizontal = 12.dp)
    )
}

@Composable
fun FilaTarea(
    o: Ocurrencia,
    nombres: Pair<String, String>,
    onMarcar: (Ocurrencia) -> Unit,
    onAbrir: (Tarea) -> Unit
) {
    val t = o.t
    val h = hoy()
    val vencida = !o.done && t.rep == null && t.due.isNotEmpty() && t.due < h
    val meta = buildList {
        if (t.hora.isNotEmpty()) add(t.hora + if (t.aviso != null) " 🔔" else "")
        if (t.rep != null) add("🔁 " + repTexto(t.rep)) else if (t.due.isNotEmpty()) add(etiquetaFecha(t.due))
        if (t.who != "both") add(nombreDe(t.who, nombres))
    }.joinToString(" · ")

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(Modifier.height(IntrinsicSize.Min).fillMaxWidth()) {
            Box(Modifier.width(5.dp).fillMaxHeight().background(colorPrio(t.prio)))
            Checkbox(checked = o.done, onCheckedChange = { onMarcar(o) })
            Column(
                Modifier
                    .weight(1f)
                    .clickable { onAbrir(t) }
                    .padding(vertical = 10.dp, horizontal = 2.dp)
            ) {
                Text(
                    t.title,
                    fontWeight = FontWeight.Medium,
                    textDecoration = if (o.done) TextDecoration.LineThrough else null,
                    color = if (o.done) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
                )
                if (meta.isNotEmpty()) {
                    Text(
                        meta,
                        fontSize = 12.sp,
                        color = if (vencida) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (t.nota.isNotEmpty()) {
                    Text(
                        t.nota,
                        fontSize = 12.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (o.done && o.notaHecho.isNotEmpty()) {
                    Text(
                        "✔ " + o.notaHecho,
                        fontSize = 12.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
private fun FilaRutina(t: Tarea, nombres: Pair<String, String>, onAbrir: (Tarea) -> Unit) {
    val meta = buildList {
        add("🔁 " + repTexto(t.rep))
        if (t.hora.isNotEmpty()) add(t.hora + if (t.aviso != null) " 🔔" else "")
        if (t.who != "both") add(nombreDe(t.who, nombres))
    }.joinToString(" · ")
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.clickable { onAbrir(t) }
    ) {
        Row(Modifier.height(IntrinsicSize.Min).fillMaxWidth()) {
            Box(Modifier.width(5.dp).fillMaxHeight().background(colorPrio(t.prio)))
            Column(Modifier.padding(12.dp)) {
                Text(t.title, fontWeight = FontWeight.Medium)
                Text(meta, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/* ----------------------------- CALENDARIO ----------------------------- */

@Composable
fun PantallaCalendario(
    lista: List<Tarea>,
    nombres: Pair<String, String>,
    onMarcar: (Ocurrencia) -> Unit,
    onAbrir: (Tarea) -> Unit,
    onNueva: (String) -> Unit
) {
    var modo by remember { mutableIntStateOf(1) } // 0 semana, 1 mes, 2 año
    var sel by remember { mutableStateOf(LocalDate.now()) }

    val titulo = when (modo) {
        0 -> {
            val ini = sel.minusDays((sel.dayOfWeek.value - 1).toLong())
            "${ini.format(FMT_DIA_MES)} – ${ini.plusDays(6).format(FMT_DIA_MES)}"
        }
        1 -> cap(sel.format(FMT_MES_ANIO))
        else -> sel.year.toString()
    }

    fun mover(n: Long) {
        sel = when (modo) {
            0 -> sel.plusWeeks(n)
            1 -> sel.plusMonths(n)
            else -> sel.plusYears(n)
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
        Box(Modifier.padding(bottom = 4.dp)) {
            FilaOpciones(listOf("0" to "Semana", "1" to "Mes", "2" to "Año"), modo.toString()) { modo = it.toInt() }
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            IconButton(onClick = { mover(-1) }) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Anterior")
            }
            Text(
                titulo,
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f).clickable { sel = LocalDate.now() }
            )
            IconButton(onClick = { mover(1) }) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Siguiente")
            }
        }

        when (modo) {
            0 -> VistaSemana(lista, nombres, sel, onMarcar, onAbrir, onNueva)
            1 -> VistaMes(lista, nombres, sel, { sel = it }, onMarcar, onAbrir, onNueva)
            else -> VistaAnio(lista, sel.year) { m ->
                sel = LocalDate.of(sel.year, m, 1)
                modo = 1
            }
        }
        Spacer(Modifier.height(90.dp))
    }
}

@Composable
private fun VistaSemana(
    lista: List<Tarea>,
    nombres: Pair<String, String>,
    sel: LocalDate,
    onMarcar: (Ocurrencia) -> Unit,
    onAbrir: (Tarea) -> Unit,
    onNueva: (String) -> Unit
) {
    val ini = sel.minusDays((sel.dayOfWeek.value - 1).toLong())
    for (i in 0..6) {
        val d = ini.plusDays(i.toLong())
        val ds = d.toString()
        val ocs = ocurrenciasEn(lista, ds)
        val esHoy = d == LocalDate.now()
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 4.dp)
        ) {
            Text(
                cap(DIAS_LARGO[i]) + " " + d.dayOfMonth,
                fontWeight = FontWeight.Bold,
                color = if (esHoy) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = { onNueva(ds) }, contentPadding = PaddingValues(horizontal = 8.dp)) {
                Text("+ Añadir")
            }
        }
        if (ocs.isEmpty()) {
            Text("Nada programado", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            for (o in ocs) {
                FilaTarea(o, nombres, onMarcar, onAbrir)
                Spacer(Modifier.height(6.dp))
            }
        }
    }
}

@Composable
private fun VistaMes(
    lista: List<Tarea>,
    nombres: Pair<String, String>,
    sel: LocalDate,
    onSel: (LocalDate) -> Unit,
    onMarcar: (Ocurrencia) -> Unit,
    onAbrir: (Tarea) -> Unit,
    onNueva: (String) -> Unit
) {
    val primero = sel.withDayOfMonth(1)
    val desfase = primero.dayOfWeek.value - 1
    val dias = sel.lengthOfMonth()
    val filas = (desfase + dias + 6) / 7
    val hoyD = LocalDate.now()

    Row(Modifier.fillMaxWidth()) {
        for (l in DIAS_LETRA) {
            Text(
                l,
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.Center,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
    for (f in 0 until filas) {
        Row(Modifier.fillMaxWidth()) {
            for (c in 0..6) {
                val n = f * 7 + c - desfase + 1
                if (n < 1 || n > dias) {
                    Box(Modifier.weight(1f).aspectRatio(1f))
                } else {
                    val d = primero.withDayOfMonth(n)
                    val ocs = ocurrenciasEn(lista, d.toString())
                    val pendientes = ocs.filter { !it.done }
                    val punto: Color? = when {
                        ocs.isEmpty() -> null
                        pendientes.isEmpty() -> MaterialTheme.colorScheme.primary
                        else -> colorPrio(pendientes.minOf { it.t.prio })
                    }
                    val elegido = d == sel
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .aspectRatio(1f)
                            .padding(2.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (elegido) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                            .then(
                                if (d == hoyD) Modifier.border(
                                    BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary),
                                    RoundedCornerShape(10.dp)
                                ) else Modifier
                            )
                            .clickable { onSel(d) },
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(n.toString(), fontSize = 14.sp, fontWeight = if (elegido) FontWeight.Bold else FontWeight.Normal)
                            Box(
                                Modifier
                                    .padding(top = 2.dp)
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(punto ?: Color.Transparent)
                            )
                        }
                    }
                }
            }
        }
    }

    val ds = sel.toString()
    val delDia = ocurrenciasEn(lista, ds)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 4.dp)
    ) {
        Text(
            cap(DIAS_LARGO[sel.dayOfWeek.value - 1]) + ", " + sel.format(FMT_DIA_MES),
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f)
        )
        TextButton(onClick = { onNueva(ds) }) { Text("+ Añadir") }
    }
    if (delDia.isEmpty()) {
        Text("Nada programado este día", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    } else {
        for (o in delDia) {
            FilaTarea(o, nombres, onMarcar, onAbrir)
            Spacer(Modifier.height(6.dp))
        }
    }
}

@Composable
private fun VistaAnio(lista: List<Tarea>, anio: Int, onMes: (Int) -> Unit) {
    for (fila in (1..12).chunked(2)) {
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (m in fila) {
                val ini = LocalDate.of(anio, m, 1)
                var total = 0
                var hechas = 0
                for (dia in 1..ini.lengthOfMonth()) {
                    val ds = ini.withDayOfMonth(dia).toString()
                    for (t in lista) {
                        if (ocurre(t, ds)) {
                            total++
                            if (Ocurrencia(t, ds).done) hechas++
                        }
                    }
                }
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    modifier = Modifier.weight(1f).clickable { onMes(m) }
                ) {
                    Column(Modifier.padding(14.dp)) {
                        Text(cap(ini.format(DateTimeFormatter.ofPattern("LLLL", ES))), fontWeight = FontWeight.Bold)
                        Text(
                            if (total == 0) "Sin tareas" else "$hechas / $total hechas",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
