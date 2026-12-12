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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.CheckCircle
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Ink = Color(0xFF20232B)
private val Muted = Color(0xFF777D89)
private val Violet = Color(0xFF7758E8)
private val Blue = Color(0xFF55B9F5)
private val GlassEdge = Color(0xFFFFFFFF)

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
            } catch (_: SecurityException) {}
            selectedUri = uri
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        nsd = getSystemService(Context.NSD_SERVICE) as NsdManager
        setContent {
            MaterialTheme(
                colorScheme = lightColorScheme(
                    background = Color(0xFFF4F5F8),
                    surface = Color.White,
                    primary = Violet,
                    secondary = Blue,
                    onBackground = Ink,
                    onSurface = Ink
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
                    override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) {}
                    override fun onServiceResolved(info: NsdServiceInfo) {
                        val host = info.host?.hostAddress ?: return
                        val item = Receiver(info.serviceName, host, info.port)
                        runOnUiThread {
                            if (found.none { it.name == item.name && it.host == item.host }) found.add(item)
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
        scanListener?.let { try { manager.stopServiceDiscovery(it) } catch (_: Exception) {} }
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
        Modifier.fillMaxSize().background(Color(0xFFF4F5F8))
    ) {
        // Soft colour blooms behind the translucent surfaces.
        Box(Modifier.size(270.dp).offset(x = 190.dp, y = (-70).dp).clip(CircleShape)
            .background(Brush.radialGradient(listOf(Color(0x6659C8FF), Color.Transparent))))
        Box(Modifier.size(240.dp).offset(x = (-115).dp, y = 250.dp).clip(CircleShape)
            .background(Brush.radialGradient(listOf(Color(0x557D65F2), Color.Transparent))))
        Column(
            Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp)
        ) {
            Row(
                Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 30.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier.size(46.dp).shadow(12.dp, RoundedCornerShape(17.dp))
                        .clip(RoundedCornerShape(17.dp))
                        .background(Brush.linearGradient(listOf(Color(0xFF7A65F1), Color(0xFF53BFF4)))),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Cast, null, tint = Color.White, modifier = Modifier.size(23.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("VIOLET RELAY", fontSize = 11.sp, letterSpacing = 2.2.sp,
                        color = Violet, fontWeight = FontWeight.ExtraBold)
                    Text("Mobile", fontSize = 21.sp, color = Ink, fontWeight = FontWeight.Bold)
                }
                GlassPill {
                    Box(Modifier.size(7.dp).background(Color(0xFF39C98A), CircleShape))
                    Spacer(Modifier.width(7.dp))
                    Text("LOCAL", color = Color(0xFF4B9E7A), fontSize = 10.sp,
                        letterSpacing = 1.2.sp, fontWeight = FontWeight.Bold)
                }
            }

            Text("Your media,", fontSize = 34.sp, lineHeight = 39.sp,
                color = Ink, fontWeight = FontWeight.Bold)
            Text("on the big screen.", fontSize = 34.sp, lineHeight = 39.sp,
                color = Ink, fontWeight = FontWeight.Bold)
            Text(
                "A simple way to find a screen on your network.",
                color = Muted, fontSize = 14.sp,
                modifier = Modifier.padding(top = 10.dp, bottom = 26.dp)
            )

            GlassCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    GlassIcon(Icons.Rounded.VideoLibrary, Color(0xFF5AAFEF))
                    Spacer(Modifier.width(13.dp))
                    Column(Modifier.weight(1f)) {
                        Text("MEDIA SOURCE", color = Muted, fontSize = 10.sp,
                            letterSpacing = 1.6.sp, fontWeight = FontWeight.Bold)
                        Text(
                            selectedUri?.lastPathSegment ?: "Choose a video to get started",
                            color = Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                    GradientButton("Browse", onPick)
                }
            }

            Row(
                Modifier.fillMaxWidth().padding(top = 29.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("AIRPLAY DEVICES", color = Ink, fontWeight = FontWeight.Bold,
                        letterSpacing = 1.35.sp, fontSize = 12.sp)
                    Text(status, color = Muted, fontSize = 12.sp,
                        modifier = Modifier.padding(top = 4.dp))
                }
                GradientButton("Scan", onScan, compact = true, icon = true)
            }

            if (receivers.isEmpty()) {
                GlassCard(Modifier.fillMaxWidth()) {
                    Column(
                        Modifier.fillMaxWidth().padding(vertical = 18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        GlassIcon(Icons.Rounded.Tv, Violet, size = 48.dp)
                        Text("Your screens will appear here", color = Ink,
                            fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(top = 11.dp))
                        Text("Keep your TV awake and on the same Wi-Fi.",
                            color = Muted, fontSize = 12.sp,
                            modifier = Modifier.padding(top = 4.dp))
                    }
                }
            } else {
                receivers.forEach { receiver ->
                    GlassCard(
                        Modifier.fillMaxWidth().padding(bottom = 10.dp)
                            .clickable { onSelect(receiver) }
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            GlassIcon(Icons.Rounded.Tv, Blue)
                            Spacer(Modifier.width(13.dp))
                            Column(Modifier.weight(1f)) {
                                Text(receiver.name, color = Ink, fontWeight = FontWeight.SemiBold)
                                Text("${receiver.host}:${receiver.port}", color = Muted, fontSize = 11.sp)
                            }
                            if (selectedReceiver == receiver) {
                                Icon(Icons.Rounded.CheckCircle, null, tint = Color(0xFF42B987))
                            } else {
                                Icon(Icons.Rounded.ChevronRight, null, tint = Color(0xFF9AA0AD))
                            }
                        }
                    }
                }
            }

            GlassCard(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 24.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    GlassIcon(Icons.Rounded.Info, Violet, size = 34.dp)
                    Spacer(Modifier.width(11.dp))
                    Text(
                        "Preview build: video selection and device discovery work. AirPlay video sending is not implemented yet.",
                        color = Muted, fontSize = 11.sp, lineHeight = 16.sp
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
        modifier.shadow(15.dp, RoundedCornerShape(25.dp), clip = false)
            .clip(RoundedCornerShape(25.dp))
            .background(
                Brush.linearGradient(
                    listOf(Color(0xF7FFFFFF), Color(0xDFFFFFFF), Color(0xBFFFFFFF))
                )
            )
            .border(
                androidx.compose.foundation.BorderStroke(
                    1.dp,
                    Brush.linearGradient(listOf(Color.White, Color(0x99FFFFFF), Color(0x80C9D1E2)))
                ),
                RoundedCornerShape(25.dp)
            )
            .padding(16.dp),
        content = content
    )
}

@Composable
private fun GlassPill(content: @Composable RowScope.() -> Unit) {
    Row(
        Modifier.shadow(8.dp, CircleShape).clip(CircleShape)
            .background(Color(0xBFFFFFFF))
            .border(1.dp, GlassEdge, CircleShape)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content
    )
}

@Composable
private fun GlassIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    size: androidx.compose.ui.unit.Dp = 42.dp
) {
    Box(
        Modifier.size(size).shadow(7.dp, RoundedCornerShape(15.dp))
            .clip(RoundedCornerShape(15.dp))
            .background(Brush.linearGradient(listOf(Color.White, Color(0xFFEFF1F8))))
            .border(1.dp, Color.White, RoundedCornerShape(15.dp)),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(size * 0.48f))
    }
}

@Composable
private fun GradientButton(
    label: String,
    onClick: () -> Unit,
    compact: Boolean = false,
    icon: Boolean = false
) {
    Row(
        Modifier.shadow(9.dp, RoundedCornerShape(15.dp))
            .clip(RoundedCornerShape(15.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF7965EB), Color(0xFF55B9F2))))
            .clickable(onClick = onClick)
            .padding(horizontal = if (compact) 14.dp else 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon) {
            Icon(Icons.Rounded.Refresh, null, tint = Color.White, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(label, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
}
