package es.vidacontigo

import android.Manifest
import android.os.Build
import android.os.Bundle
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import java.util.Locale

class MainActivity : ComponentActivity() {
    private var tts: TextToSpeech? = null
    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        Store.init(this); Alarms.channel(this); Alarms.scheduleAll(this)
        tts = TextToSpeech(this) { if (it == TextToSpeech.SUCCESS) tts?.language = Locale("es", "ES") }
        setContent { App { t -> if (Store.voice) tts?.speak(t, TextToSpeech.QUEUE_FLUSH, null, "vc") } }
    }
    override fun onDestroy() { tts?.shutdown(); super.onDestroy() }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun App(speak: (String) -> Unit) {
    val d = LocalDensity.current
    val colors = if (Store.contrast)
        lightColorScheme(primary = Color.Black, onPrimary = Color.White, background = Color.White, surface = Color.White,
            onSurface = Color.Black, secondaryContainer = Color(0xFFFFEB3B), onSecondaryContainer = Color.Black)
    else lightColorScheme(primary = Color(0xFF0B6E6E), secondaryContainer = Color(0xFFD9EFEC),
        background = Color(0xFFFFFBF5), surface = Color(0xFFFFFBF5), onSurface = Color(0xFF1B2430))
    CompositionLocalProvider(LocalDensity provides Density(d.density, Store.scale)) {
        MaterialTheme(colorScheme = colors) {
            var tab by remember { mutableIntStateOf(0) }
            var ok by remember { mutableStateOf(Store.consent) }
            val perm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
            LaunchedEffect(Unit) { if (Build.VERSION.SDK_INT >= 33) perm.launch(Manifest.permission.POST_NOTIFICATIONS) }
            if (!ok) AlertDialog(onDismissRequest = {}, title = { Text("Antes de empezar") },
                text = { Text("Tus datos se guardan solo en este teléfono. Los mensajes que escribes al asistente se envían a un servicio de IA para responderte. Esta app no sustituye a un médico ni a los servicios de emergencia.") },
                confirmButton = { TextButton({ Store.consent = true; ok = true }) { Text("Entiendo y acepto") } })
            val names = listOf("Inicio" to "🏠", "Asistente" to "💬", "Salud" to "💊", "Agenda" to "📅", "Ayuda" to "🆘")
            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                topBar = {
                    Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("VIDA CONTIGO", style = MaterialTheme.typography.titleLarge)
                        Button({ tab = 4 }, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB3261E))) { Text("SOS") }
                    }
                },
                bottomBar = {
                    NavigationBar {
                        names.forEachIndexed { i, n ->
                            NavigationBarItem(selected = tab == i, onClick = { tab = i }, icon = { Text(n.second) }, label = { Text(n.first) })
                        }
                    }
                }
            ) { pad ->
                Box(Modifier.padding(pad)) {
                    when (tab) { 0 -> Home { tab = it }; 1 -> Chat(speak); 2 -> Health(); 3 -> Agenda(); else -> Help() }
                }
            }
        }
    }
}
