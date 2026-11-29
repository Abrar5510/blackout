package app.blackout

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.blackout.ui.CardsScreen
import app.blackout.ui.ChatScreen
import app.blackout.ui.HomeScreen
import app.blackout.ui.RelayScreen
import app.blackout.ui.SosScreen
import app.blackout.ui.TriageScreen

enum class Screen { HOME, TRIAGE, CARDS, SOS, CHAT, RELAY }

/** State shared across one help request: triage → cards → SOS. */
class Session {
    val answers = mutableStateListOf<Answer>()
    var result by mutableStateOf<TriageStep?>(null)
    var triageSource by mutableStateOf<Source?>(null)
    val triageSummary get() = answers.joinToString("; ") { "${it.question} ${it.answer}" }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = // High contrast: black text on the red buttons (~6:1), white on black elsewhere.
                darkColorScheme(primary = Color(0xFFFF5252), onPrimary = Color.Black, background = Color.Black, surface = Color(0xFF121212))) {
                App()
            }
        }
    }
}

@Composable
fun App() {
    var screen by remember { mutableStateOf(Screen.HOME) }
    var session by remember { mutableStateOf(Session()) }
    val online = rememberOnline()
    val ctx = LocalContext.current
    BackHandler(screen != Screen.HOME) { screen = Screen.HOME }

    Column(Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding()) {
        // Connectivity banner
        Text(
            if (online) "Online" else "No network: on-device AI only",
            Modifier.fillMaxWidth().background(if (online) Color(0xFF1B5E20) else Color(0xFFB71C1C)).padding(6.dp),
            color = Color.White, fontWeight = FontWeight.Bold,
        )
        Column(Modifier.weight(1f).padding(16.dp)) {
            when (screen) {
                Screen.HOME -> HomeScreen(
                    onHelp = { session = Session(); screen = Screen.TRIAGE },
                    onChat = { screen = Screen.CHAT },
                    onRelay = { screen = Screen.RELAY },
                )
                Screen.TRIAGE -> TriageScreen(session, onDone = { screen = Screen.CARDS })
                Screen.CARDS -> CardsScreen(session, onSos = { screen = Screen.SOS })
                Screen.SOS -> SosScreen(session, onDone = { screen = Screen.HOME })
                Screen.CHAT -> ChatScreen()
                Screen.RELAY -> RelayScreen()
            }
        }
        // Permanent: the app adds information, it never replaces calling emergency services.
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(
                onClick = { ctx.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${Config.emergencyNumber}"))) },
                Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD50000)),
            ) { Text("Call ${Config.emergencyNumber}", fontSize = 20.sp, color = Color.White) }
        }
    }
}

@Composable
fun rememberOnline(): Boolean {
    val ctx = LocalContext.current
    val cm = remember { ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager }
    fun now() = cm.getNetworkCapabilities(cm.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
    var online by remember { mutableStateOf(now()) }
    DisposableEffect(cm) {
        // Track the default network and trust the callback's own data: re-querying activeNetwork inside
        // onLost can still return the network being lost, which left the banner stuck on "Online".
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(n: Network, c: NetworkCapabilities) {
                online = c.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            }
            override fun onLost(n: Network) { online = false }
        }
        cm.registerDefaultNetworkCallback(cb)
        onDispose { cm.unregisterNetworkCallback(cb) }
    }
    return online
}
