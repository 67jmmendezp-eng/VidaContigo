@file:OptIn(ExperimentalMaterial3Api::class)
package es.vidacontigo

import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

private val ES = Locale("es", "ES")

@Composable fun Card2(content: @Composable ColumnScope.() -> Unit) = Card(
    Modifier.fillMaxWidth().padding(vertical = 6.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(2.dp, Color(0xFF8A8478))
) { Column(Modifier.padding(16.dp), content = content) }

@Composable fun Big(text: String, primary: Boolean = true, onClick: () -> Unit) {
    val m = Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(top = 6.dp)
    if (primary) Button(onClick, m) { Text(text, fontWeight = FontWeight.Bold, fontSize = 18.sp) }
    else OutlinedButton(onClick, m) { Text(text, fontWeight = FontWeight.Bold, fontSize = 18.sp) }
}
@Composable fun Label(t: String) = Text(t.uppercase(), fontWeight = FontWeight.Bold, fontSize = 14.sp, color = MaterialTheme.colorScheme.primary)

fun pickTime(c: Context, onPick: (LocalTime) -> Unit) = TimePickerDialog(c, { _, h, m -> onPick(LocalTime.of(h, m)) }, 8, 0, true).show()
fun dial112(c: Context) { runCatching { c.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:112")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }

@Composable fun Home(go: (Int) -> Unit) {
    val ctx = LocalContext.current; val today = LocalDate.now()
    val nx = Store.doses(today).firstOrNull { it.state == 'P' }
    val up = Store.rems.filter { Store.occurs(it, today) && !Store.isDone(it, today) }.minByOrNull { it.time ?: LocalTime.MAX }
    val h = LocalTime.now().hour
    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp)) {
        Text(if (h < 13) "Buenos días" else if (h < 20) "Buenas tardes" else "Buenas noches", style = MaterialTheme.typography.headlineLarge)
        Text(today.format(DateTimeFormatter.ofPattern("EEEE d 'de' MMMM", ES)))
        Card2 {
            Label("Próxima medicación")
            if (nx != null) {
                Text("${nx.time} · ${nx.med.name}", style = MaterialTheme.typography.titleLarge); Text(nx.med.dose)
                Big("Ya la he tomado") { Store.take(ctx, nx, "T") }
                Big("No la tomaré", false) { Store.take(ctx, nx, "S") }
            } else Text("No tienes tomas pendientes hoy.")
        }
        Card2 {
            Label("Próximo aviso de hoy")
            if (up != null) { Text("${up.time ?: "Todo el día"} · ${up.title}", style = MaterialTheme.typography.titleLarge) } else Text("No tienes avisos hoy.")
        }
        Big("Hablar con mi asistente") { go(1) }
    }
}

@Composable fun Health() {
    val ctx = LocalContext.current; val today = LocalDate.now()
    var name by remember { mutableStateOf("") }; var dose by remember { mutableStateOf("") }; var stock by remember { mutableStateOf("") }
    val times = remember { mutableStateListOf<LocalTime>() }; val days = remember { mutableStateListOf<Int>() }
    val doses = Store.doses(today)
    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp)) {
        Text("Mi medicación de hoy", style = MaterialTheme.typography.headlineSmall)
        Card2 {
            if (doses.isEmpty()) Text("Sin medicación registrada.")
            doses.forEach { d ->
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) { Text("${d.time} · ${d.med.name}", fontWeight = FontWeight.Bold); Text(d.med.dose, color = Color(0xFF46505C)) }
                    Text(when (d.state) { 'T' -> "Tomada ✓"; 'S' -> "Omitida"; else -> "Pendiente" }, fontWeight = FontWeight.Bold)
                }
                if (d.state == 'P') { Big("Tomada") { Store.take(ctx, d, "T") }; Big("Omitir", false) { Store.take(ctx, d, "S") } }
            }
            Text("Una toma solo se marca como tomada cuando tú lo confirmas.", fontSize = 14.sp)
        }
        Card2 {
            Text("Añadir medicamento", style = MaterialTheme.typography.titleLarge)
            OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text("Nombre") })
            OutlinedTextField(dose, { dose = it }, Modifier.fillMaxWidth(), label = { Text("Dosis (como en tu receta)") })
            Text("Horas: " + if (times.isEmpty()) "ninguna" else times.sorted().joinToString(", "))
            Big("Añadir hora", false) { pickTime(ctx) { if (it !in times) times.add(it) } }
            Text("Días (sin marcar = todos)")
            Row(Modifier.horizontalScroll(rememberScrollState())) {
                listOf(1 to "L", 2 to "M", 3 to "X", 4 to "J", 5 to "V", 6 to "S", 7 to "D").forEach { (n, l) ->
                    FilterChip(n in days, { if (n in days) days.remove(n) else days.add(n) }, { Text(l) }, Modifier.padding(end = 6.dp))
                }
            }
            OutlinedTextField(stock, { stock = it.filter(Char::isDigit) }, Modifier.fillMaxWidth(), label = { Text("Pastillas que tienes (opcional)") })
            Big("Guardar medicamento") {
                if (name.isNotBlank()) {
                    Store.addMed(ctx, Med(System.currentTimeMillis(), name.trim(), dose.ifBlank { "Según receta" },
                        times.sorted().ifEmpty { listOf(LocalTime.of(9, 0)) }, days.toSet(), stock.toIntOrNull()))
                    name = ""; dose = ""; stock = ""; times.clear(); days.clear()
                }
            }
            Text("La app no diagnostica ni cambia dosis. Consulta siempre con tu médico o farmacéutico.", fontSize = 14.sp)
        }
        if (Store.meds.isNotEmpty()) Card2 {
            Text("Mis medicamentos", style = MaterialTheme.typography.titleLarge)
            Store.meds.toList().forEach { m ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(m.times.joinToString(", ") + " · " + m.name + (m.stock?.let { " · quedan $it" + if (it <= 5) " ⚠ renueva la receta" else "" } ?: ""), Modifier.weight(1f))
                    TextButton({ Store.delMed(ctx, m) }) { Text("Quitar") }
                }
            }
        }
    }
}

@Composable fun Agenda() {
    val ctx = LocalContext.current
    var ym by remember { mutableStateOf(YearMonth.now()) }; var sel by remember { mutableStateOf(LocalDate.now()) }
    var title by remember { mutableStateOf("") }; var time by remember { mutableStateOf<LocalTime?>(null) }; var rep by remember { mutableStateOf("") }
    val cs = MaterialTheme.colorScheme
    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton({ ym = ym.minusMonths(1) }) { Text("◀") }
            Text(ym.format(DateTimeFormatter.ofPattern("MMMM yyyy", ES)).replaceFirstChar { it.uppercase() }, Modifier.weight(1f), textAlign = TextAlign.Center, fontWeight = FontWeight.Bold)
            TextButton({ ym = ym.plusMonths(1) }) { Text("▶") }
        }
        Row { listOf("L", "M", "X", "J", "V", "S", "D").forEach { Text(it, Modifier.weight(1f), textAlign = TextAlign.Center) } }
        val off = ym.atDay(1).dayOfWeek.value - 1
        for (r in 0 until (off + ym.lengthOfMonth() + 6) / 7) Row {
            for (c in 0 until 7) {
                val n = r * 7 + c - off + 1
                if (n < 1 || n > ym.lengthOfMonth()) Spacer(Modifier.weight(1f)) else {
                    val d = ym.atDay(n); val has = Store.rems.any { Store.occurs(it, d) }
                    Box(Modifier.weight(1f).padding(2.dp).heightIn(min = 48.dp)
                        .background(if (d == sel) cs.primary else Color.Transparent, RoundedCornerShape(12.dp))
                        .border(if (d == LocalDate.now()) 3.dp else 0.dp, cs.primary, RoundedCornerShape(12.dp))
                        .clickable { sel = d }, contentAlignment = Alignment.Center) {
                        Text("$n" + if (has) "•" else "", color = if (d == sel) cs.onPrimary else cs.onSurface)
                    }
                }
            }
        }
        Card2 {
            Text(sel.format(DateTimeFormatter.ofPattern("EEEE d 'de' MMMM", ES)), style = MaterialTheme.typography.titleLarge)
            val l = Store.rems.filter { Store.occurs(it, sel) }.sortedBy { it.time ?: LocalTime.MAX }
            if (l.isEmpty()) Text("Nada apuntado este día.")
            l.forEach { r ->
                val done = Store.isDone(r, sel)
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("${r.time ?: "Todo el día"}${if (r.repeat.isNotEmpty()) " · se repite" else ""}\n${r.title}", Modifier.weight(1f), fontWeight = FontWeight.Bold)
                    if (done) Text("Hecho ✓") else TextButton({ Store.log["R|${r.id}|$sel"] = "T"; Store.save(); Alarms.scheduleAll(ctx) }) { Text("Hecho") }
                    TextButton({ Store.delRem(ctx, r) }) { Text("Borrar") }
                }
            }
        }
        Card2 {
            Text("Apuntar en este día", style = MaterialTheme.typography.titleLarge)
            OutlinedTextField(title, { title = it }, Modifier.fillMaxWidth(), label = { Text("¿Qué quieres apuntar?") })
            Big(if (time == null) "Hora (opcional; con hora te aviso)" else "Hora: $time", false) { pickTime(ctx) { time = it } }
            Row(Modifier.horizontalScroll(rememberScrollState())) {
                listOf("" to "No se repite", "d" to "Cada día", "w" to "Cada semana", "m" to "Cada mes", "y" to "Cada año").forEach { (k, l) ->
                    FilterChip(rep == k, { rep = k }, { Text(l) }, Modifier.padding(end = 6.dp))
                }
            }
            Big("Guardar") {
                if (title.isNotBlank()) { Store.addRem(ctx, Reminder(System.currentTimeMillis(), title.trim(), sel, time, rep)); title = ""; time = null; rep = "" }
            }
        }
    }
}

@Composable fun Chat(speak: (String) -> Unit) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    val msgs = remember { mutableStateListOf<Pair<Boolean, String>>() }
    var input by remember { mutableStateOf("") }; var busy by remember { mutableStateOf(false) }
    var pendingMed by remember { mutableStateOf<Med?>(null) }
    val list = rememberLazyListState()
    LaunchedEffect(msgs.size) { if (msgs.isNotEmpty()) list.animateScrollToItem(msgs.size - 1) }
    fun send(t: String) {
        if (t.isBlank() || busy) return
        val hist = msgs.map { (if (it.first) "user" else "assistant") to it.second }
        msgs.add(true to t); input = ""; busy = true
        scope.launch {
            val r = Assistant.handle(t, hist, ctx)
            msgs.add(false to r.text); speak(r.text)
            if (r.med != null) pendingMed = r.med
            if (r.emergency) msgs.add(false to "⚠ Pulsa el botón 🚨 112 para llamar.")
            busy = false
        }
    }
    val mic = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let { send(it) }
    }
    pendingMed?.let { m ->
        AlertDialog(onDismissRequest = { pendingMed = null }, title = { Text("¿Añado este medicamento?") },
            text = { Text("${m.name}\n${m.dose}\nTodos los días a las ${m.times[0]}") },
            confirmButton = { TextButton({ Store.addMed(ctx, m); msgs.add(false to "Hecho. He añadido «${m.name}»."); pendingMed = null }) { Text("Sí, añadir") } },
            dismissButton = { TextButton({ pendingMed = null }) { Text("No") } })
    }
    Column(Modifier.fillMaxSize().padding(12.dp)) {
        LazyColumn(Modifier.weight(1f), state = list) {
            if (msgs.isEmpty()) items(1) { Text("Escribe o pulsa 🎤. Prueba: «Añade ir a la farmacia mañana a las 8 y media», «¿Qué tengo hoy?» o «Estoy triste».", color = Color(0xFF46505C)) }
            items(msgs.size) { i ->
                val (user, t) = msgs[i]
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = if (user) Arrangement.End else Arrangement.Start) {
                    Surface(shape = RoundedCornerShape(16.dp), color = if (user) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface,
                        border = BorderStroke(2.dp, Color(0xFF8A8478))) { Text(t, Modifier.padding(12.dp)) }
                }
            }
            if (busy) items(1) { Text("Pensando…") }
        }
        OutlinedTextField(input, { input = it }, Modifier.fillMaxWidth(), placeholder = { Text("Escribe aquí…") },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send), keyboardActions = KeyboardActions(onSend = { send(input) }))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.weight(1f)) { Big("Enviar") { send(input) } }
            Box(Modifier.weight(1f)) { Big("🎤 Hablar", false) { runCatching { mic.launch(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM).putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-ES")) } } }
            Box(Modifier.weight(1f)) { Big("🚨 112", false) { dial112(ctx) } }
        }
    }
}

@Composable fun Help() {
    val ctx = LocalContext.current; var url by remember { mutableStateOf(Store.serverUrl) }
    val red = ButtonDefaults.buttonColors(containerColor = Color(0xFFB3261E))
    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp)) {
        Button({ dial112(ctx) }, Modifier.fillMaxWidth().height(96.dp), colors = red) { Text("🚑 Ambulancia · 112", fontSize = 22.sp, fontWeight = FontWeight.Bold) }
        Spacer(Modifier.height(10.dp))
        Button({ dial112(ctx) }, Modifier.fillMaxWidth().height(96.dp), colors = red) { Text("🚨 Emergencias · 112", fontSize = 22.sp, fontWeight = FontWeight.Bold) }
        Card2 { Text("En España el 112 atiende ambulancias, policía y bomberos. Se abre el marcador con el número listo; pulsa llamar.", fontSize = 14.sp) }
        Card2 {
            Text("Ajustes", style = MaterialTheme.typography.titleLarge)
            Text("Tamaño del texto")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button({ Store.scale = (Store.scale - 0.1f).coerceAtLeast(0.8f); Store.savePrefs() }) { Text("A−") }
                Button({ Store.scale = (Store.scale + 0.1f).coerceAtMost(1.6f); Store.savePrefs() }) { Text("A+") }
            }
            Big("Alto contraste: ${if (Store.contrast) "sí" else "no"}", false) { Store.contrast = !Store.contrast; Store.savePrefs() }
            Big("Leer respuestas en voz alta: ${if (Store.voice) "sí" else "no"}", false) { Store.voice = !Store.voice; Store.savePrefs() }
            Big("Permitir alarmas exactas", false) {
                if (Build.VERSION.SDK_INT >= 31) runCatching { ctx.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${ctx.packageName}"))) }
            }
            OutlinedTextField(url, { url = it }, Modifier.fillMaxWidth(), label = { Text("Servidor del asistente (https://…)") })
            Big("Guardar servidor") { Store.serverUrl = url }
            Big("Borrar todos mis datos", false) { Store.wipe(ctx) }
        }
        Card2 { Text("VIDA CONTIGO no es un servicio médico ni de emergencias y no garantiza detectar emergencias. Tus datos se guardan solo en este teléfono.", fontSize = 14.sp) }
    }
}
