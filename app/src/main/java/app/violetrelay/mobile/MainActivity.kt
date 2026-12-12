package app.violetrelay.mobile

import android.content.Context
import android.net.Uri
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Ink = Color(0xFF080B13)
private val Panel = Color(0xB81C2433)
private val Edge = Color(0x45FFFFFF)
private val Cyan = Color(0xFF8CE7FF)
private val Lavender = Color(0xFFB9A8FF)

data class Receiver(val name: String, val host: String, val port: Int)

class MainActivity : ComponentActivity() {
    private var nsd: NsdManager? = null
    private val found = mutableStateListOf<Receiver>()
    private var selectedUri by mutableStateOf<Uri?>(null)
    private var scanStatus by mutableStateOf("Ready to discover AirPlay devices")
    private var scanListener: NsdManager.DiscoveryListener? = null
    private var selectedReceiver by mutableStateOf<Receiver?>(null)

    private val pickVideo = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            try {
                contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: SecurityException) {
                // Some document providers do not offer persistable permissions.
            }
            selectedUri = uri
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        nsd = getSystemService(Context.NSD_SERVICE) as NsdManager
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    background = Ink,
                    surface = Panel,
                    primary = Cyan,
                    secondary = Lavender
                )
            ) {
                RelayHome(
                    receivers = found,
                    selectedUri = selectedUri,
                    selectedReceiver = selectedReceiver,
                    status = scanStatus,
                    onPick = { pickVideo.launch(arrayOf("video/*")) },
                    onScan = { scanAirPlay() },
                    onSelect = { selectedReceiver = it }
                )
            }
        }
    }

    private fun scanAirPlay() {
        found.clear()
        scanStatus = "Searching your local network…"
        val manager = nsd ?: return
        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(serviceType: String) {
                runOnUiThread { scanStatus = "Searching your local network…" }
            }

            override fun onServiceFound(service: NsdServiceInfo) {
                manager.resolveService(service, object : NsdManager.ResolveListener {
                    override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) {
                        // Receiver could disappear during discovery; ignore and continue scanning.
                    }

                    override fun onServiceResolved(info: NsdServiceInfo) {
                        val host = info.host?.hostAddress ?: return
                        val item = Receiver(info.serviceName, host, info.port)
                        runOnUiThread {
                            if (found.none { it.name == item.name && it.host == item.host }) {
                                found.add(item)
                            }
                            scanStatus = "${found.size} receiver(s) found"
                        }
                    }
                })
            }

            override fun onServiceLost(service: NsdServiceInfo) {
                runOnUiThread {
                    found.removeAll { it.name == service.serviceName }
                    if (selectedReceiver?.name == service.serviceName) selectedReceiver = null
                    scanStatus = "${found.size} receiver(s) found"
                }
            }

            override fun onDiscoveryStopped(serviceType: String) {}

            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                runOnUiThread { scanStatus = "Discovery failed ($errorCode)" }
                try { manager.stopServiceDiscovery(this) } catch (_: Exception) {}
            }

            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}
        }

        scanListener?.let {
            try { manager.stopServiceDiscovery(it) } catch (_: Exception) {}
        }
        scanListener = listener

        try {
            manager.discoverServices("_airplay._tcp.", NsdManager.PROTOCOL_DNS_SD, listener)
        } catch (e: Exception) {
            scanStatus = "Could not start discovery: ${e.message ?: "unknown error"}"
        }
    }

    override fun onDestroy() {
        try { scanListener?.let { nsd?.stopServiceDiscovery(it) } } catch (_: Exception) {}
        super.onDestroy()
    }
}

@Composable
private fun RelayHome(
    receivers: List<Receiver>,
    selectedUri: Uri?,
    selectedReceiver: Receiver?,
    status: String,
    onPick: () -> Unit,
    onScan: () -> Unit,
    onSelect: (Receiver) -> Unit
) {
    Box(
        Modifier.fillMaxSize().background(
            Brush.linearGradient(listOf(Color(0xFF111B2A), Ink, Color(0xFF17132A)))
        )
    ) {
        Column(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 20.dp)) {
            Row(
                Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 22.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier.size(42.dp).clip(RoundedCornerShape(15.dp))
                        .background(Brush.linearGradient(listOf(Cyan.copy(.35f), Lavender.copy(.35f))))
                        .border(1.dp, Edge, RoundedCornerShape(15.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Cast, null, tint = Color.White)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        "VIOLET RELAY",
                        fontSize = 12.sp,
                        letterSpacing = 2.sp,
                        color = Cyan,
                        fontWeight = FontWeight.Bold
                    )
                    Text("Mobile", fontSize = 21.sp, color = Color.White, fontWeight = FontWeight.SemiBold)
                }
                Surface(
                    color = Color(0x332CE3B5),
                    shape = CircleShape,
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0x665DE8C1))
                ) {
                    Row(
                        Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(Modifier.size(6.dp).background(Color(0xFF62E6BD), CircleShape))
                        Spacer(Modifier.width(7.dp))
                        Text(
                            "LOCAL",
                            color = Color(0xFF9DF3D9),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp
                        )
                    }
                }
            }

            Text(
                "Your media,\non the big screen.",
                fontSize = 31.sp,
                lineHeight = 36.sp,
                color = Color.White,
                fontWeight = FontWeight.Bold
            )
            Text(
                "Choose a video and find an AirPlay receiver on your Wi-Fi.",
                color = Color(0xFFABB7CA),
                fontSize = 14.sp,
                modifier = Modifier.padding(top = 9.dp, bottom = 22.dp)
            )

            GlassCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.VideoLibrary, null, tint = Cyan, modifier = Modifier.size(23.dp))
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            "MEDIA SOURCE",
                            color = Cyan,
                            fontSize = 10.sp,
                            letterSpacing = 1.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            selectedUri?.lastPathSegment ?: "No video selected",
                            color = Color.White,
                            fontSize = 14.sp,
                            maxLines = 1
                        )
                    }
                    Button(
                        onClick = onPick,
                        shape = RoundedCornerShape(13.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFFDAF5FF),
                            contentColor = Ink
                        )
                    ) {
                        Text("Browse")
                    }
                }
            }

            Row(
                Modifier.fillMaxWidth().padding(top = 24.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "AIRPLAY DEVICES",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.2.sp,
                        fontSize = 12.sp
                    )
                    Text(
                        status,
                        color = Color(0xFF9BA9BC),
                        fontSize = 12.sp,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
                OutlinedButton(
                    onClick = onScan,
                    shape = RoundedCornerShape(13.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Edge)
                ) {
                    Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(16.dp), tint = Cyan)
                    Spacer(Modifier.width(6.dp))
                    Text("Scan", color = Color.White)
                }
            }

            if (receivers.isEmpty()) {
                GlassCard(Modifier.fillMaxWidth()) {
                    Box(
                        Modifier.fillMaxWidth().height(104.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Rounded.Tv, null, tint = Lavender, modifier = Modifier.size(27.dp))
                            Text(
                                "No receivers discovered yet",
                                color = Color.White,
                                modifier = Modifier.padding(top = 8.dp),
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                "Keep your TV awake and on the same Wi-Fi.",
                                color = Color(0xFF9BA9BC),
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(9.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    items(receivers) { receiver ->
                        GlassCard(
                            Modifier.fillMaxWidth().clickable { onSelect(receiver) }
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Tv, null, tint = Cyan, modifier = Modifier.size(25.dp))
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(receiver.name, color = Color.White, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        "${receiver.host}:${receiver.port}",
                                        color = Color(0xFF9BA9BC),
                                        fontSize = 11.sp
                                    )
                                }
                                if (selectedReceiver == receiver) {
                                    Text("SELECTED", color = Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                } else {
                                    Icon(Icons.Rounded.ChevronRight, null, tint = Lavender)
                                }
                            }
                        }
                    }
                }
            }

            GlassCard(Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Info, null, tint = Lavender)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        "Preview build: device discovery and file selection work. AirPlay media sending is not yet ported.",
                        color = Color(0xFFBAC4D4),
                        fontSize = 11.sp,
                        lineHeight = 15.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun GlassCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier.clip(RoundedCornerShape(22.dp))
            .background(
                Brush.linearGradient(
                    listOf(Color(0xB82D3B50), Color(0x88303A50), Color(0x663C3155))
                )
            )
            .border(1.dp, Edge, RoundedCornerShape(22.dp))
            .padding(16.dp),
        content = content
    )
}
