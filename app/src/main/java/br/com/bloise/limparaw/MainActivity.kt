package br.com.bloise.limparaw

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope

private const val DRIVE_SCOPE = "https://www.googleapis.com/auth/drive"

private val THEME_OPTIONS = listOf("sistema" to "Sistema", "claro" to "Claro", "escuro" to "Escuro")

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("aparencia", Context.MODE_PRIVATE)
        setContent {
            var theme by remember { mutableStateOf(prefs.getString("tema", "sistema") ?: "sistema") }
            val dark = when (theme) {
                "claro" -> false
                "escuro" -> true
                else -> isSystemInDarkTheme()
            }
            // Ícones das barras do Android acompanham o tema escolhido.
            SideEffect {
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = !dark
                    isAppearanceLightNavigationBars = !dark
                }
                window.statusBarColor = if (dark) 0xFF111113.toInt() else 0xFFFFFFFF.toInt()
                window.navigationBarColor = window.statusBarColor
            }
            val colors = if (dark) {
                darkColorScheme(primary = Color(0xFFFF8A50), surface = Color(0xFF111113))
            } else {
                lightColorScheme(primary = Color(0xFFE65100))
            }
            MaterialTheme(colorScheme = colors) {
                Surface(Modifier.fillMaxSize()) {
                    MainScreen(theme = theme, onTheme = {
                        theme = it
                        prefs.edit().putString("tema", it).apply()
                    })
                }
            }
        }
    }
}

@Composable
fun MainScreen(theme: String, onTheme: (String) -> Unit, vm: MainViewModel = viewModel()) {
    val context = LocalContext.current
    val client = remember { Identity.getAuthorizationClient(context) }
    var confirm by remember { mutableStateOf(false) }

    fun deliver(result: AuthorizationResult) {
        val token = result.accessToken
        if (token != null && DRIVE_SCOPE in result.grantedScopes) vm.load(token)
        else vm.status = "Acesso ao Drive não foi concedido."
    }

    val consent = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { activityResult ->
        try {
            deliver(client.getAuthorizationResultFromIntent(activityResult.data))
        } catch (e: Exception) {
            vm.status = "Login cancelado ou recusado: ${e.message}"
        }
    }

    fun connect() {
        val request = AuthorizationRequest.builder()
            .setRequestedScopes(listOf(Scope(DRIVE_SCOPE)))
            .build()
        client.authorize(request)
            .addOnSuccessListener { result ->
                val pending = result.pendingIntent
                if (result.hasResolution() && pending != null) {
                    consent.launch(IntentSenderRequest.Builder(pending.intentSender).build())
                } else {
                    deliver(result)
                }
            }
            .addOnFailureListener { vm.status = "Erro na autorização: ${it.message}" }
    }

    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp)) {
        Text("Limpa RAW", style = MaterialTheme.typography.headlineMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            THEME_OPTIONS.forEach { (value, label) ->
                FilterChip(selected = theme == value, onClick = { onTheme(value) }, label = { Text(label) })
            }
        }
        Text(vm.status, Modifier.padding(vertical = 8.dp))
        if (vm.busy) LinearProgressIndicator(Modifier.fillMaxWidth())

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { connect() }, enabled = !vm.busy) {
                Text(if (vm.connected) "Atualizar" else "Conectar ao Drive")
            }
            if (vm.files.isNotEmpty()) {
                OutlinedButton(onClick = vm::toggleAll, enabled = !vm.busy) {
                    Text("Marcar/limpar todos")
                }
            }
        }

        LazyColumn(Modifier.weight(1f)) {
            items(vm.files, key = { it.id }) { file ->
                val enabled = file.canTrash && !vm.busy
                Row(
                    Modifier.fillMaxWidth()
                        .clickable(enabled = enabled) { vm.toggle(file.id) }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(
                        checked = file.id in vm.selected,
                        onCheckedChange = { vm.toggle(file.id) },
                        enabled = enabled,
                    )
                    Column {
                        Text(file.name)
                        Text(
                            "${formatSize(file.size)} · ${file.modified}" +
                                if (file.canTrash) "" else " · sem permissão",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        }

        val chosen = vm.files.filter { it.id in vm.selected }
        if (chosen.isNotEmpty()) {
            Button(
                onClick = { confirm = true },
                enabled = !vm.busy,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Apagar ${chosen.size} (${formatSize(chosen.sumOf { it.size })})")
            }
        }

        if (confirm) {
            AlertDialog(
                onDismissRequest = { confirm = false },
                title = { Text("Mover para a lixeira?") },
                text = {
                    Text(
                        "${chosen.size} arquivos, ${formatSize(chosen.sumOf { it.size })}. " +
                            "Dá para restaurar pelo Drive por 30 dias."
                    )
                },
                confirmButton = {
                    TextButton(onClick = { confirm = false; vm.trashSelected() }) {
                        Text("Mover")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { confirm = false }) { Text("Cancelar") }
                },
            )
        }
    }
}
