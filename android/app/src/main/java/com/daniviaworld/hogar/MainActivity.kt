package com.daniviaworld.hogar

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

class MainActivity : ComponentActivity() {
    private val permisoNotif =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Avisos.crearCanal(this)
        Avisos.encolarSync(this)
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            permisoNotif.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        setContent { HogarApp() }
    }
}

@Composable
fun HogarApp() {
    val ctx = LocalContext.current
    var oscuro by remember { mutableStateOf(Prefs.tema(ctx) == "oscuro") }
    val flujoUsuario = remember { Repo.authFlow() }
    val usuario by flujoUsuario.collectAsState(initial = Repo.auth.currentUser)
    var novedad by remember { mutableStateOf<Novedad?>(null) }

    LaunchedEffect(oscuro) {
        val a = ctx as? ComponentActivity ?: return@LaunchedEffect
        val transp = android.graphics.Color.TRANSPARENT
        a.enableEdgeToEdge(
            statusBarStyle = if (oscuro) SystemBarStyle.dark(transp) else SystemBarStyle.light(transp, transp),
            navigationBarStyle = if (oscuro) SystemBarStyle.dark(transp) else SystemBarStyle.light(transp, transp)
        )
    }

    LaunchedEffect(usuario?.uid) {
        if (usuario != null) novedad = Updater.buscar()
    }

    HogarTheme(oscuro) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            if (usuario == null) {
                LoginScreen()
            } else {
                Principal(
                    oscuro = oscuro,
                    onTema = {
                        oscuro = it
                        Prefs.setTema(ctx, if (it) "oscuro" else "claro")
                    },
                    onNovedad = { novedad = it }
                )
            }
            novedad?.let { n -> ActualizacionDialog(n) { novedad = null } }
        }
    }
}

@Composable
fun LoginScreen() {
    var email by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    var mensaje by remember { mutableStateOf<String?>(null) }
    var cargando by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    Column(
        Modifier
            .fillMaxSize()
            .systemBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Image(painterResource(R.drawable.ic_logo), contentDescription = null, modifier = Modifier.size(88.dp))
        Spacer(Modifier.height(14.dp))
        Text("Danivia Hogar", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        Text(
            "Las tareas de casa, a medias",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(28.dp))
        OutlinedTextField(
            value = email,
            onValueChange = { email = it },
            label = { Text("Correo") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = pass,
            onValueChange = { pass = it },
            label = { Text("Contraseña") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            modifier = Modifier.fillMaxWidth()
        )
        mensaje?.let {
            Spacer(Modifier.height(10.dp))
            Text(it, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
        }
        Spacer(Modifier.height(18.dp))
        Button(
            onClick = {
                if (email.isBlank() || pass.isEmpty()) {
                    mensaje = "Escribe tu correo y tu contraseña"
                } else {
                    cargando = true
                    mensaje = null
                    scope.launch {
                        try {
                            Repo.auth.signInWithEmailAndPassword(email.trim(), pass).await()
                        } catch (e: Exception) {
                            mensaje = "Correo o contraseña incorrectos"
                        }
                        cargando = false
                    }
                }
            },
            enabled = !cargando,
            modifier = Modifier.fillMaxWidth().height(50.dp)
        ) {
            if (cargando) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp) else Text("Entrar")
        }
        TextButton(onClick = {
            if (email.isBlank()) {
                mensaje = "Escribe tu correo y pulsa de nuevo"
            } else {
                scope.launch {
                    mensaje = try {
                        Repo.auth.sendPasswordResetEmail(email.trim()).await()
                        "Te hemos enviado un correo para cambiar la contraseña"
                    } catch (e: Exception) {
                        "No se pudo enviar el correo"
                    }
                }
            }
        }) { Text("He olvidado la contraseña") }
    }
}

@Composable
fun ActualizacionDialog(n: Novedad, onCerrar: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var descargando by remember { mutableStateOf(false) }
    var aviso by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!descargando) onCerrar() },
        title = { Text("Nueva versión ${n.version}") },
        text = {
            Column {
                Text("Hay una versión nueva de Danivia Hogar. ¿La instalamos ahora?")
                if (n.notas.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(n.notas.take(300), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (descargando) {
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.size(10.dp))
                        Text("Descargando…")
                    }
                }
                aviso?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !descargando,
                onClick = {
                    if (!Updater.puedeInstalar(ctx)) {
                        aviso = "Activa «Permitir de esta fuente» y vuelve a pulsar Actualizar."
                        Updater.pedirPermiso(ctx)
                    } else {
                        descargando = true
                        aviso = null
                        scope.launch {
                            val f = Updater.descargar(ctx, n)
                            descargando = false
                            if (f != null) {
                                Updater.instalar(ctx, f)
                                onCerrar()
                            } else {
                                aviso = "No se pudo descargar. Inténtalo de nuevo."
                            }
                        }
                    }
                }
            ) { Text("Actualizar") }
        },
        dismissButton = {
            TextButton(enabled = !descargando, onClick = onCerrar) { Text("Más tarde") }
        }
    )
}
