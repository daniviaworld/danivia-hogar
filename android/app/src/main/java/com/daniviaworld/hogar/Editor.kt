package com.daniviaworld.hogar

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

private fun aMillis(ds: String): Long =
    (if (ds.isEmpty()) LocalDate.now() else LocalDate.parse(ds))
        .atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

private fun deMillis(ms: Long): String =
    Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate().toString()

@Composable
private fun Etiqueta(texto: String) {
    Text(
        texto,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 4.dp)
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EditorSheet(estado: EditorEstado, nombres: Pair<String, String>, onCerrar: () -> Unit) {
    val t = estado.tarea
    var titulo by remember { mutableStateOf(t?.title ?: "") }
    var prio by remember { mutableIntStateOf(t?.prio ?: 2) }
    var who by remember { mutableStateOf(t?.who ?: "both") }
    var due by remember { mutableStateOf(t?.due ?: estado.fecha) }
    var hora by remember { mutableStateOf(t?.hora ?: "") }
    var aviso by remember { mutableStateOf(t?.aviso) }
    var repTipo by remember { mutableStateOf(t?.rep?.tipo ?: "") }
    var dias by remember { mutableStateOf(t?.rep?.dias?.toSet() ?: emptySet()) }
    var nota by remember { mutableStateOf(t?.nota ?: "") }
    var verFecha by remember { mutableStateOf(false) }
    var verHora by remember { mutableStateOf(false) }
    var confirmarBorrar by remember { mutableStateOf(false) }
    var errorTitulo by remember { mutableStateOf(false) }

    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    fun guardar() {
        val tt = titulo.trim()
        if (tt.isEmpty()) {
            errorTitulo = true
            return
        }
        var d = due
        val horaFinal = hora
        val avisoFinal = if (horaFinal.isEmpty()) null else aviso
        if ((repTipo.isNotEmpty() || avisoFinal != null) && d.isEmpty()) d = hoy()
        val rep = when (repTipo) {
            "dia" -> Rep("dia")
            "sem" -> {
                val lista = if (dias.isEmpty()) listOf(LocalDate.parse(d).dayOfWeek.value - 1) else dias.sorted()
                Rep("sem", lista)
            }
            "mes" -> Rep("mes")
            else -> null
        }
        val base = t ?: Tarea(id = nuevoId(), created = System.currentTimeMillis())
        Repo.guardar(
            base.copy(
                title = tt, prio = prio, who = who, due = d, hora = horaFinal,
                aviso = avisoFinal, rep = rep, nota = nota.trim()
            )
        )
        onCerrar()
    }

    ModalBottomSheet(onDismissRequest = onCerrar, sheetState = sheet) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .imePadding()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                if (t == null) "Nueva tarea" else "Editar tarea",
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )
            OutlinedTextField(
                value = titulo,
                onValueChange = { titulo = it; errorTitulo = false },
                label = { Text("¿Qué hay que hacer?") },
                isError = errorTitulo,
                supportingText = if (errorTitulo) ({ Text("Escribe un título") }) else null,
                modifier = Modifier.fillMaxWidth()
            )

            Etiqueta("Prioridad")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (p in 1..3) {
                    FilterChip(selected = prio == p, onClick = { prio = p }, label = { Text(nombrePrio(p)) })
                }
            }

            Etiqueta("Para")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = who == "both", onClick = { who = "both" }, label = { Text("Los dos") })
                FilterChip(selected = who == "a", onClick = { who = "a" }, label = { Text(nombres.first) })
                FilterChip(selected = who == "b", onClick = { who = "b" }, label = { Text(nombres.second) })
            }

            Etiqueta(if (repTipo.isEmpty()) "Fecha" else "Empieza el")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = { verFecha = true }) {
                    Text(if (due.isEmpty()) "Sin fecha" else esFecha(due))
                }
                FilterChip(selected = due == hoy(), onClick = { due = hoy() }, label = { Text("Hoy") })
                FilterChip(
                    selected = due == LocalDate.now().plusDays(1).toString(),
                    onClick = { due = LocalDate.now().plusDays(1).toString() },
                    label = { Text("Mañana") }
                )
                if (due.isNotEmpty() && repTipo.isEmpty()) {
                    TextButton(onClick = { due = "" }) { Text("Quitar") }
                }
            }

            Etiqueta("Hora")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = { verHora = true }) { Text(if (hora.isEmpty()) "Sin hora" else hora) }
                if (hora.isNotEmpty()) {
                    TextButton(onClick = { hora = ""; aviso = null }) { Text("Quitar") }
                }
            }

            if (hora.isNotEmpty()) {
                Etiqueta("Avisarme en el móvil")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val opciones = listOf<Pair<Int?, String>>(
                        null to "No", 0 to "A la hora", 10 to "10 min antes", 30 to "30 min antes", 60 to "1 h antes"
                    )
                    for ((v, nombre) in opciones) {
                        FilterChip(selected = aviso == v, onClick = { aviso = v }, label = { Text(nombre) })
                    }
                }
            }

            Etiqueta("Repetir")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = repTipo == "", onClick = { repTipo = "" }, label = { Text("No") })
                FilterChip(selected = repTipo == "dia", onClick = { repTipo = "dia" }, label = { Text("Cada día") })
                FilterChip(selected = repTipo == "sem", onClick = { repTipo = "sem" }, label = { Text("Semanal") })
                FilterChip(selected = repTipo == "mes", onClick = { repTipo = "mes" }, label = { Text("Mensual") })
            }
            if (repTipo == "sem") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (i in 0..6) {
                        FilterChip(
                            selected = i in dias,
                            onClick = { dias = if (i in dias) dias - i else dias + i },
                            label = { Text(DIAS_CORTO[i]) }
                        )
                    }
                }
                Text(
                    "Elige los días de la semana (si no eliges ninguno, se usa el día de la fecha).",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            OutlinedTextField(
                value = nota,
                onValueChange = { nota = it },
                label = { Text("Observaciones (opcional)") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(4.dp))
            Button(onClick = { guardar() }, modifier = Modifier.fillMaxWidth().height(50.dp)) {
                Text(if (t == null) "Añadir tarea" else "Guardar cambios")
            }
            if (t != null) {
                TextButton(onClick = { confirmarBorrar = true }, modifier = Modifier.fillMaxWidth()) {
                    Text("Eliminar tarea", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }

    if (verFecha) {
        val st = rememberDatePickerState(initialSelectedDateMillis = aMillis(due))
        DatePickerDialog(
            onDismissRequest = { verFecha = false },
            confirmButton = {
                TextButton(onClick = {
                    st.selectedDateMillis?.let { due = deMillis(it) }
                    verFecha = false
                }) { Text("Aceptar") }
            },
            dismissButton = { TextButton(onClick = { verFecha = false }) { Text("Cancelar") } }
        ) { DatePicker(state = st) }
    }

    if (verHora) {
        val ini = if (hora.isEmpty()) listOf(9, 0) else hora.split(":").map { it.toInt() }
        val st = rememberTimePickerState(initialHour = ini[0], initialMinute = ini[1], is24Hour = true)
        AlertDialog(
            onDismissRequest = { verHora = false },
            confirmButton = {
                TextButton(onClick = {
                    hora = "%02d:%02d".format(st.hour, st.minute)
                    if (aviso == null) aviso = 0
                    verHora = false
                }) { Text("Aceptar") }
            },
            dismissButton = { TextButton(onClick = { verHora = false }) { Text("Cancelar") } },
            text = { TimePicker(state = st) }
        )
    }

    if (confirmarBorrar && t != null) {
        AlertDialog(
            onDismissRequest = { confirmarBorrar = false },
            title = { Text("¿Eliminar «${t.title}»?") },
            text = { Text("Se borrará para los dos.") },
            confirmButton = {
                TextButton(onClick = {
                    Repo.borrar(listOf(t.id))
                    confirmarBorrar = false
                    onCerrar()
                }) { Text("Eliminar", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmarBorrar = false }) { Text("Cancelar") } }
        )
    }
}

@Composable
fun NotaDialog(o: Ocurrencia, onCerrar: () -> Unit) {
    var texto by remember { mutableStateOf(o.notaHecho) }
    AlertDialog(
        onDismissRequest = onCerrar,
        title = { Text("Observación") },
        text = {
            Column {
                Text(o.t.title, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = texto,
                    onValueChange = { texto = it },
                    label = { Text("¿Cómo ha ido?") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                Repo.guardarNotaHecho(o.t, o.ds, texto)
                onCerrar()
            }) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = onCerrar) { Text("Cancelar") } }
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AjustesSheet(
    nombres: Pair<String, String>,
    oscuro: Boolean,
    onTema: (Boolean) -> Unit,
    tareas: List<Tarea>,
    onNovedad: (Novedad) -> Unit,
    onCerrar: () -> Unit
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var nA by remember { mutableStateOf(nombres.first) }
    var nB by remember { mutableStateOf(nombres.second) }
    var disp by remember { mutableStateOf(Prefs.dispositivo(ctx)) }
    var buscando by remember { mutableStateOf(false) }
    var confirmar by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(onDismissRequest = onCerrar, sheetState = sheet) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Ajustes", fontSize = 20.sp, fontWeight = FontWeight.Bold)

            Text("Nombres (los ven los dos)", fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = nA, onValueChange = { nA = it }, singleLine = true,
                    label = { Text("Persona 1") }, modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = nB, onValueChange = { nB = it }, singleLine = true,
                    label = { Text("Persona 2") }, modifier = Modifier.weight(1f)
                )
            }
            OutlinedButton(onClick = {
                if (nA.isNotBlank() && nB.isNotBlank()) {
                    Repo.guardarNombres(nA.trim(), nB.trim())
                    Toast.makeText(ctx, "Nombres guardados", Toast.LENGTH_SHORT).show()
                }
            }) { Text("Guardar nombres") }

            HorizontalDivider()
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Modo oscuro (solo en este móvil)", modifier = Modifier.weight(1f))
                Switch(checked = oscuro, onCheckedChange = onTema)
            }

            HorizontalDivider()
            Text("Avisos en este móvil", fontWeight = FontWeight.SemiBold)
            Text(
                "Elige de quién quieres recibir los avisos con hora.",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val ops = listOf("todos" to "De todos", "a" to nombres.first, "b" to nombres.second)
                for ((v, n) in ops) {
                    FilterChip(
                        selected = disp == v,
                        onClick = {
                            disp = v
                            Prefs.setDispositivo(ctx, v)
                            Avisos.programar(ctx, tareas)
                        },
                        label = { Text(n) }
                    )
                }
            }

            HorizontalDivider()
            Text("Datos", fontWeight = FontWeight.SemiBold)
            OutlinedButton(
                onClick = {
                    val ids = tareas.filter { it.rep == null && it.done }.map { it.id }
                    confirmar = "¿Borrar ${ids.size} tareas hechas?" to { Repo.borrar(ids) }
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Limpiar tareas hechas") }
            OutlinedButton(
                onClick = {
                    val ids = tareas.map { it.id }
                    confirmar = "¿Borrar TODAS las tareas (${ids.size}) para los dos?" to { Repo.borrar(ids) }
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Borrar todo", color = MaterialTheme.colorScheme.error) }

            HorizontalDivider()
            Text("Versión ${BuildConfig.VERSION_NAME}", fontWeight = FontWeight.SemiBold)
            OutlinedButton(
                enabled = !buscando,
                onClick = {
                    buscando = true
                    scope.launch {
                        val n = Updater.buscar()
                        buscando = false
                        if (n != null) {
                            onCerrar()
                            onNovedad(n)
                        } else {
                            Toast.makeText(ctx, "Ya tienes la última versión", Toast.LENGTH_SHORT).show()
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text(if (buscando) "Buscando…" else "Buscar actualizaciones") }

            TextButton(
                onClick = {
                    Cache.guardar(ctx, emptyList())
                    Avisos.programar(ctx, emptyList())
                    Repo.auth.signOut()
                    onCerrar()
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Cerrar sesión", color = MaterialTheme.colorScheme.error) }
        }
    }

    confirmar?.let { (texto, accion) ->
        AlertDialog(
            onDismissRequest = { confirmar = null },
            title = { Text(texto) },
            text = { Text("No se puede deshacer.") },
            confirmButton = {
                TextButton(onClick = {
                    accion()
                    confirmar = null
                }) { Text("Borrar", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmar = null }) { Text("Cancelar") } }
        )
    }
}
