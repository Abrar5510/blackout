package app.blackout.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Color as AColor
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import app.blackout.Ai
import app.blackout.Answer
import app.blackout.Config
import app.blackout.DecisionTree
import app.blackout.MyReport
import app.blackout.Reports
import app.blackout.Session
import app.blackout.Sos
import app.blackout.SosFields
import app.blackout.Source
import app.blackout.Triage
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import com.google.firebase.ai.DownloadStatus
import com.google.firebase.ai.OnDeviceModelStatus
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

// ---------- shared bits ----------

@Composable
fun Badge(source: Source?) {
    if (source == null) return
    val (label, color) = when (source) {
        Source.ON_DEVICE -> "On-device" to Color(0xFF2E7D32)
        Source.IN_CLOUD -> "Cloud" to Color(0xFF1565C0)
        Source.RULES -> "Offline rules" to Color(0xFF616161)
    }
    Text(
        label + if (Ai.fast && source == Source.ON_DEVICE) " · Power-saver AI on" else "",
        Modifier.background(color, RoundedCornerShape(50)).padding(horizontal = 12.dp, vertical = 4.dp),
        color = Color.White, fontWeight = FontWeight.Bold,
    )
}

@Composable
fun BigButton(text: String, onClick: () -> Unit, enabled: Boolean = true) =
    Button(onClick, Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(vertical = 4.dp), enabled = enabled) {
        Text(text, fontSize = 22.sp)
    }

@Composable
fun H(text: String) = Text(text, color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 8.dp))

@Composable
fun P(text: String, color: Color = Color.White) = Text(text, color = color, fontSize = 18.sp, modifier = Modifier.padding(vertical = 2.dp))

private fun prefs(ctx: Context) = ctx.getSharedPreferences("blackout", Context.MODE_PRIVATE)

private fun hasLocation(ctx: Context) =
    ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

// ---------- F1 Home + readiness ----------

@Composable
fun HomeScreen(onHelp: () -> Unit, onChat: () -> Unit, onRelay: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf<OnDeviceModelStatus?>(null) }
    var progress by remember { mutableStateOf("") }
    var contacts by remember { mutableStateOf(prefs(ctx).getString("contacts", "").orEmpty()) }
    var locationOk by remember { mutableStateOf(hasLocation(ctx)) }
    var reports by remember { mutableStateOf(emptyList<MyReport>()) }
    val askLocation = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { locationOk = it }

    LaunchedEffect(Unit) {
        Ai.refreshBattery(ctx)
        status = runCatching { Ai.onDeviceStatus() }.getOrNull()
    }
    DisposableEffect(Unit) {
        val reg = Reports.listenMine { reports = it }
        onDispose { reg?.remove() }
    }

    val (cardsVersion, cards) = remember { Config.cards() }
    val modelOk = status == OnDeviceModelStatus.AVAILABLE
    val signedIn = Reports.uid != null
    val ready = modelOk && cards.isNotEmpty() && locationOk && contacts.isNotBlank() && signedIn

    Column(Modifier.verticalScroll(rememberScrollState())) {
        H(if (ready) "✅ Ready for blackout" else "Get ready before a disaster")
        P(
            "On-device AI: " + when (status) {
                OnDeviceModelStatus.AVAILABLE -> "available" + if (Ai.stable) " (Gemini Nano)" else " (Gemini Nano 4 preview)"
                OnDeviceModelStatus.DOWNLOADING -> "downloading $progress"
                OnDeviceModelStatus.DOWNLOADABLE -> "not downloaded"
                else -> "unsupported on this phone (offline triage uses fixed rules)"
            },
            if (modelOk) Color.Green else Color.Yellow,
        )
        if (status == OnDeviceModelStatus.DOWNLOADABLE) OutlinedButton(onClick = {
            scope.launch {
                status = OnDeviceModelStatus.DOWNLOADING
                Ai.download()?.collect { s ->
                    when (s) {
                        is DownloadStatus.DownloadInProgress -> progress = "${s.totalBytesDownloaded / 1_000_000} MB"
                        is DownloadStatus.DownloadCompleted -> status = OnDeviceModelStatus.AVAILABLE
                        is DownloadStatus.DownloadFailed -> status = OnDeviceModelStatus.DOWNLOADABLE
                        else -> {}
                    }
                }
            }
        }) { Text("Download on-device model") }
        P("First-aid cards: ${cards.size} (v$cardsVersion)", Color.Green)
        P("Report sync: " + if (signedIn) "ready" else "connect once to sign in", if (signedIn) Color.Green else Color.Yellow)
        P("Location: " + if (locationOk) "allowed" else "not allowed", if (locationOk) Color.Green else Color.Yellow)
        if (!locationOk) OutlinedButton(onClick = { askLocation.launch(Manifest.permission.ACCESS_FINE_LOCATION) }) { Text("Allow location") }
        OutlinedTextField(
            contacts, { contacts = it; prefs(ctx).edit().putString("contacts", it).apply() },
            Modifier.fillMaxWidth(), label = { Text("Emergency contacts (phone numbers, comma-separated)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
        )
        Spacer(Modifier.height(12.dp))
        BigButton("🆘 I need help", onHelp)
        BigButton("Ask a question", onChat)
        BigButton("Relay someone's SOS", onRelay)
        if (reports.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            H("My reports")
            reports.forEach { P("${it.status.uppercase()} · ${it.sos.take(40)}…", if (it.status == "queued") Color.Yellow else Color.Green) }
        }
    }
}

// ---------- F2 Triage (ONLY_ON_DEVICE, decision tree fallback) ----------

@Composable
fun TriageScreen(session: Session, onDone: () -> Unit) {
    val ctx = LocalContext.current
    val cards = remember { Config.cards().second }
    val known = remember { cards.map { it.id }.toSet() }
    var step by remember { mutableStateOf<app.blackout.TriageStep?>(null) }

    LaunchedEffect(session.answers.size) {
        step = null
        Ai.refreshBattery(ctx)
        // Once the rules take over, keep them for this session so questions stay consistent.
        val fromModel = if (session.triageSource == Source.RULES) null else runCatching {
            val r = Ai.text(Ai.triage, Triage.prompt(session.answers, cards))
            Triage.parse(r.text, known, session.answers.size)?.also { session.triageSource = r.source }
        }.getOrNull()
        val next = fromModel ?: DecisionTree.next(session.answers).also { session.triageSource = Source.RULES }
        if (next.done) { session.result = next; onDone() } else step = next
    }

    Column {
        Badge(session.triageSource)
        Spacer(Modifier.height(12.dp))
        val s = step
        if (s == null) CircularProgressIndicator() else {
            H(s.question)
            s.options.forEach { opt -> BigButton(opt, { session.answers.add(Answer(s.question, opt)) }) }
        }
    }
}

// ---------- F3 Cards (verified content, never generated) ----------

@Composable
fun CardsScreen(session: Session, onSos: () -> Unit) {
    val result = session.result ?: return
    val byId = remember { Config.cards().second.associateBy { it.id } }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Badge(session.triageSource)
            H("Urgency: ${result.urgency.uppercase()}")
            if (result.cardIds.isEmpty()) P("No first-aid card matched. Stay where it's safe and send an SOS.")
        }
        items(result.cardIds.mapNotNull { byId[it] }) { c ->
            Column(Modifier.fillMaxWidth().background(Color(0xFF1E1E1E), RoundedCornerShape(12.dp)).padding(12.dp)) {
                H(c.title)
                c.steps.forEachIndexed { i, s -> P("${i + 1}. $s") }
                c.doNot.forEach { P("✕ $it", Color(0xFFFF8A80)) }
                Text("Source: ${c.source}", color = Color.Gray, fontSize = 13.sp)
            }
        }
        item {
            Text(Config.disclaimer, color = Color.Gray, fontSize = 13.sp)
            BigButton("Send SOS", onSos)
        }
    }
}

// ---------- F4 SOS + F5 photo tags + F8 QR show ----------

private val PHOTO_TAGS = mapOf(
    "structural_collapse" to "COL", "fire" to "FIR", "flooding" to "FLD",
    "electrical_hazard" to "ELE", "chemical_spill" to "CHM", "injury_bleeding" to null,
)

@SuppressLint("MissingPermission")
@Composable
fun SosScreen(session: Session, onDone: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val result = session.result
    val cardIds = result?.cardIds.orEmpty()
    var people by remember { mutableStateOf("1") }
    var injured by remember { mutableStateOf(if (result?.urgency == "stable") "0" else "1") }
    var trapped by remember { mutableStateOf(if ("trapped_crush" in cardIds) "1" else "0") }
    var note by remember { mutableStateOf("") }
    val photoTags = remember { mutableStateListOf<String>() }
    var photoSource by remember { mutableStateOf<Source?>(null) }
    var busy by remember { mutableStateOf(false) }
    var packet by remember { mutableStateOf<String?>(null) }
    var saved by remember { mutableStateOf(false) }
    var noFix by remember { mutableStateOf(false) }
    var qr by remember { mutableStateOf<Bitmap?>(null) }
    val askLocation = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}

    val takePhoto = rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) { bmp ->
        if (bmp == null) return@rememberLauncherForActivityResult
        scope.launch {
            busy = true
            runCatching {
                val r = Ai.image(Ai.photo, bmp, "List hazards visible in this disaster photo. Reply with JSON only: " +
                    "{\"tags\": [one or more of ${PHOTO_TAGS.keys.joinToString(", ")}], \"description\": \"one line\"}")
                val raw = r.text.orEmpty()
                val arr = JSONObject(raw.substring(raw.indexOf('{'), raw.lastIndexOf('}') + 1)).getJSONArray("tags")
                photoTags.clear()
                photoTags.addAll((0 until arr.length()).map(arr::getString).filter { it in PHOTO_TAGS })
                photoSource = r.source
            }
            busy = false // the photo itself is never uploaded; only the tags are kept
        }
    }

    fun build() = scope.launch {
        busy = true
        if (!hasLocation(ctx)) askLocation.launch(Manifest.permission.ACCESS_FINE_LOCATION)
        val loc = if (!hasLocation(ctx)) null else withTimeoutOrNull(15_000) {
            // GPS works without mobile data.
            LocationServices.getFusedLocationProviderClient(ctx)
                .getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, CancellationTokenSource().token).await()
        } ?: runCatching { LocationServices.getFusedLocationProviderClient(ctx).lastLocation.await() }.getOrNull()

        // On-device note compression; the user's own words if the model isn't there.
        val sosResult = runCatching {
            Ai.text(Ai.sos, "Compress this emergency situation into one note of at most 60 characters for an SMS. " +
                "Keep the most important facts (who, injury, where). Reply with the note only.\n" +
                "Triage: ${session.triageSummary}\nUser note: $note")
        }.getOrNull()

        val hazards = buildSet {
            if ("gas_leak" in cardIds) add("GAS")
            if ("smoke_fire" in cardIds) add("FIR")
            if ("trapped_crush" in cardIds) add("COL")
            photoTags.mapNotNull { PHOTO_TAGS[it] }.forEach(::add)
        }.toList()
        val nInjured = injured.toIntOrNull() ?: 0
        val nTrapped = trapped.toIntOrNull() ?: 0
        val reportId = UUID.randomUUID().toString()
        val f = SosFields(
            shortId = reportId.replace("-", "").take(4).uppercase(),
            lat = loc?.latitude ?: 0.0, lng = loc?.longitude ?: 0.0, accuracyM = loc?.accuracy?.toInt() ?: 9999,
            timeUtc = SimpleDateFormat("HH:mm", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(Date()),
            people = people.toIntOrNull() ?: 1, injured = nInjured,
            critical = if (result?.urgency == "critical" && nInjured > 0) 1 else 0, trapped = nTrapped,
            hazards = hazards,
            needs = buildList { if (nInjured > 0) add("MED"); if (nTrapped > 0) add("EXT") },
            note = sosResult?.text?.trim() ?: note,
        )
        val p = Sos.build(f)
        val sources = buildMap {
            session.triageSource?.let { put("triage", it.name) }
            put("sos", sosResult?.source?.name ?: Source.RULES.name)
            photoSource?.let { put("photo", it.name) }
        }
        noFix = loc == null
        saved = Reports.save(reportId, Sos.parse(p) ?: f, p, session.triageSummary, photoTags.toList(), sources)
        packet = p
        qr = qrBitmap(Reports.qrPayload(reportId, p, session.triageSummary, photoTags.toList()))
        busy = false
    }

    Column(Modifier.verticalScroll(rememberScrollState())) {
        val p = packet
        if (p == null) {
            H("Your SOS")
            Row { NumberField("People here", people) { people = it }; NumberField("Injured", injured) { injured = it }; NumberField("Trapped", trapped) { trapped = it } }
            OutlinedTextField(note, { note = it }, Modifier.fillMaxWidth(), label = { Text("What's happening? (optional)") })
            OutlinedButton(onClick = { takePhoto.launch(null) }, enabled = !busy) { Text("📷 Add photo of damage") }
            if (photoTags.isNotEmpty()) Row { Badge(photoSource); Spacer(Modifier.width(8.dp)); P(photoTags.joinToString()) }
            BigButton(if (busy) "Working…" else "Create SOS", { build() }, enabled = !busy)
        } else {
            H("SOS ready (${p.length}/160)")
            Text(p, color = Color.White, fontSize = 16.sp, modifier = Modifier.background(Color(0xFF1E1E1E)).padding(12.dp))
            if (noFix) P("No GPS fix: this SOS has no location. Add a landmark to the note, or step outside and create it again.", Color.Yellow)
            if (saved) P("Saved. It will sync on its own when the network returns.", Color.Green)
            else P("Not saved to the cloud queue: this phone hasn't signed in yet (needs network once). Send it by text or QR.", Color.Yellow)
            BigButton("Send as text message", {
                val to = prefs(ctx).getString("contacts", "").orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() }
                ctx.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + to.joinToString(";"))).putExtra("sms_body", p))
            })
            P("No signal? Let a nearby phone scan this:")
            qr?.let { Image(it.asImageBitmap(), "SOS QR code", Modifier.fillMaxWidth().aspectRatio(1f)) }
            BigButton("Done", onDone)
        }
    }
}

@Composable
private fun NumberField(label: String, value: String, onChange: (String) -> Unit) =
    OutlinedTextField(
        value, { onChange(it.filter(Char::isDigit).take(2)) }, Modifier.width(110.dp).padding(end = 6.dp),
        label = { Text(label) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
    )

private fun qrBitmap(text: String, size: Int = 720): Bitmap {
    val m = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size)
    return Bitmap.createBitmap(size, size, Bitmap.Config.RGB_565).apply {
        for (x in 0 until size) for (y in 0 until size) setPixel(x, y, if (m[x, y]) AColor.BLACK else AColor.WHITE)
    }
}

// ---------- F6 Help chat (PREFER_IN_CLOUD, falls back to on-device) ----------

private data class Msg(val fromUser: Boolean, val text: String, val source: Source? = null)

@Composable
fun ChatScreen() {
    val scope = rememberCoroutineScope()
    val msgs = remember { mutableStateListOf<Msg>() }
    var input by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    fun send() {
        val q = input.trim().ifEmpty { return }
        input = ""
        // On-device inference is single-turn: resend a short summary of recent turns each time.
        val history = msgs.takeLast(4).joinToString("\n") { (if (it.fromUser) "User: " else "Assistant: ") + it.text.take(300) }
        msgs.add(Msg(true, q))
        scope.launch {
            busy = true
            val r = runCatching {
                Ai.text(Ai.chat, "You are Blackout, a calm emergency helper during a disaster. Give short, practical, " +
                    "safe steps. If life is at risk, tell them to call ${Config.emergencyNumber} first.\n$history\nUser: $q\nAssistant:")
            }.getOrNull()
            msgs.add(Msg(false, r?.text?.trim() ?: "AI isn't available right now. Use the first-aid cards or call ${Config.emergencyNumber}.", r?.source ?: Source.RULES))
            busy = false
        }
    }

    Column {
        LazyColumn(Modifier.weight(1f)) {
            items(msgs) { m ->
                Column(Modifier.padding(vertical = 6.dp)) {
                    if (!m.fromUser) Badge(m.source)
                    P((if (m.fromUser) "You: " else "") + m.text, if (m.fromUser) Color(0xFFBBDEFB) else Color.White)
                }
            }
            if (busy) item { CircularProgressIndicator() }
        }
        Row {
            OutlinedTextField(input, { input = it }, Modifier.weight(1f), label = { Text("e.g. How do I purify water?") })
            Button(onClick = { send() }, enabled = !busy, modifier = Modifier.padding(start = 8.dp)) { Text("Ask") }
        }
    }
}

// ---------- F8 QR relay: scan a neighbour's SOS and upload it for them ----------

@Composable
fun RelayScreen() {
    val ctx = LocalContext.current
    var last by remember { mutableStateOf<String?>(null) }
    Column {
        H("Relay an SOS")
        P("If you have signal, scan the QR code on a phone that doesn't. Their report is uploaded for them.")
        BigButton("Scan QR code", {
            GmsBarcodeScanning.getClient(ctx).startScan()
                .addOnSuccessListener { code ->
                    val id = code.rawValue?.let(Reports::relay)
                    last = when {
                        id != null -> "Relayed report ${id.take(8)} ✅"
                        Reports.uid == null -> "This phone isn't signed in yet: connect once, then scan again."
                        else -> "That isn't a Blackout SOS code."
                    }
                }
                .addOnFailureListener { Toast.makeText(ctx, "Scan failed: ${it.message}", Toast.LENGTH_LONG).show() }
        })
        last?.let { P(it, Color.Green) }
    }
}
