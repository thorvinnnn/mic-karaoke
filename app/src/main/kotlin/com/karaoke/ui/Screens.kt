@file:OptIn(ExperimentalMaterial3Api::class)

package com.karaoke.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.karaoke.*
import kotlinx.coroutines.delay

// ───────────────────────── Beranda ─────────────────────────

@Composable
fun HomeScreen(onMic: () -> Unit, onPlayer: () -> Unit) {
    Column(
        Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState()).padding(20.dp),
    ) {
        Spacer(Modifier.height(28.dp))
        Text("Karaoke WiFi", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
        Text(
            "Dua HP, satu panggung. Suara mic dikirim lewat WiFi dan diputar bersama lagu dari YouTube.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp, bottom = 28.dp),
        )
        RoleCard("🎤", "HP Mic", "Menyanyi di HP ini. Atur efek suara: Echo, Reverb, Auto Tune, dan lainnya.", onMic)
        Spacer(Modifier.height(14.dp))
        RoleCard("🔊", "HP Player", "Putar lagu di HP ini dan sambungkan ke speaker. Suara mic masuk lewat WiFi.", onPlayer)

        SectionTitle("Cara pakai")
        AppCard {
            Text("1. Kedua HP terhubung ke WiFi yang sama (atau salah satu menyalakan hotspot).", style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(6.dp))
            Text("2. HP Player: buka aplikasi ini, pilih HP Player, tekan Mulai.", style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(6.dp))
            Text("3. HP Mic: pilih HP Mic, pilih HP Player yang muncul, tekan Mulai.", style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(6.dp))
            Text("4. Di HP Player, buka YouTube dan putar lagu karaoke.", style = MaterialTheme.typography.bodyMedium)
        }
        Spacer(Modifier.height(20.dp))
        Text("Versi 1.0", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
    }
}

@Composable
private fun RoleCard(emoji: String, title: String, desc: String, onClick: () -> Unit) = Card(
    onClick = onClick,
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(24.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
) {
    Row(Modifier.padding(20.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        Text(emoji, style = MaterialTheme.typography.displaySmall)
        Spacer(Modifier.width(16.dp))
        Column {
            Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(desc, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
        }
    }
}

@Composable
private fun TopBar(title: String, onBack: () -> Unit) = Row(
    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
    modifier = Modifier.padding(top = 8.dp),
) {
    TextButton(onClick = onBack) { Text("← Kembali") }
    Spacer(Modifier.weight(1f))
    Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    Spacer(Modifier.width(16.dp))
}

// ───────────────────────── HP Mic ─────────────────────────

@Composable
fun MicScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("app", Context.MODE_PRIVATE) }
    var ip by remember { mutableStateOf(prefs.getString("ip", "") ?: "") }
    var devices by remember { mutableStateOf(listOf<Device>()) }
    var running by remember { mutableStateOf(Engine.micRunning) }
    var level by remember { mutableFloatStateOf(0f) }
    var rtt by remember { mutableIntStateOf(-1) }
    var loss by remember { mutableIntStateOf(0) }
    var connected by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        val finder = Finder(ctx) { devices = it }
        finder.start()
        onDispose { finder.stop() }
    }
    LaunchedEffect(devices) {
        if (ip.isBlank() && devices.isNotEmpty()) ip = devices.first().host
    }
    LaunchedEffect(Unit) {
        while (true) {
            running = Engine.micRunning
            level = Engine.micLevel
            rtt = Engine.rttMs
            loss = Engine.remoteLoss
            connected = running && System.currentTimeMillis() - Engine.lastPongMs < 3500
            delay(120)
        }
    }

    fun start() {
        val target = ip.trim()
        if (target.isEmpty()) {
            Toast.makeText(ctx, "Pilih atau isi alamat IP HP Player dulu", Toast.LENGTH_SHORT).show()
            return
        }
        prefs.edit().putString("ip", target).apply()
        Engine.rttMs = -1
        Engine.lastPongMs = 0
        ContextCompat.startForegroundService(ctx, Intent(ctx, MicService::class.java).putExtra("ip", target))
    }

    val perms = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) start()
        else Toast.makeText(ctx, "Izin mikrofon diperlukan", Toast.LENGTH_LONG).show()
    }

    Column(Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
        TopBar("HP Mic", onBack)

        SectionTitle("Hubungkan ke HP Player")
        AppCard {
            if (devices.isEmpty()) {
                Text(
                    "Mencari HP Player di WiFi ini… Pastikan HP Player sudah menekan Mulai.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Text("HP Player ditemukan:", style = MaterialTheme.typography.bodyMedium)
                Row(
                    Modifier.horizontalScroll(rememberScrollState()).padding(top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    devices.forEach { d ->
                        FilterChip(
                            selected = ip == d.host,
                            onClick = { ip = d.host },
                            label = { Text("${d.name.removePrefix("Karaoke-")} · ${d.host}") },
                        )
                    }
                }
            }
            OutlinedTextField(
                value = ip, onValueChange = { ip = it }, singleLine = true,
                label = { Text("Alamat IP HP Player (manual)") },
                placeholder = { Text("contoh 192.168.1.5") },
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            )
        }

        Spacer(Modifier.height(16.dp))
        BigButton(if (running) "Berhenti" else "Mulai kirim suara", running) {
            if (running) ctx.stopService(Intent(ctx, MicService::class.java))
            else {
                val need = mutableListOf(Manifest.permission.RECORD_AUDIO)
                if (Build.VERSION.SDK_INT >= 33) need.add(Manifest.permission.POST_NOTIFICATIONS)
                perms.launch(need.toTypedArray())
            }
        }
        Spacer(Modifier.height(12.dp))
        when {
            !running -> StatusLine(Idle, "Belum aktif")
            connected -> StatusLine(Good,
                "Tersambung · jaringan ~${(rtt / 2).coerceAtLeast(1)} ms" + if (loss > 0) " · hilang $loss%" else "")
            else -> StatusLine(Warn, "Mengirim… menunggu jawaban HP Player")
        }
        Spacer(Modifier.height(10.dp))
        Text("Level suara", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Meter(level, Modifier.padding(top = 4.dp))
        Text(
            "Tips: pakai earphone kabel untuk memantau suara sendiri, dan jauhkan mic dari speaker agar tidak howling.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 10.dp),
        )

        SectionTitle("Preset suara")
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Fx.presets.forEach { p ->
                FilterChip(selected = Fx.active == p.name, onClick = { Fx.applyPreset(p) }, label = { Text("${p.emoji} ${p.name}") })
            }
        }

        SectionTitle("Mikrofon")
        AppCard(Modifier.padding(bottom = 10.dp)) { ParamRow(Fx.gain) }

        SectionTitle("Efek suara")
        Fx.units.forEach { FxCard(it) }
        Spacer(Modifier.height(24.dp))
    }
}

// ───────────────────────── HP Player ─────────────────────────

@Composable
fun PlayerScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("app", Context.MODE_PRIVATE) }
    var running by remember { mutableStateOf(Engine.playerRunning) }
    var connected by remember { mutableStateOf(false) }
    var muted by remember { mutableStateOf(Engine.muted) }
    var ips by remember { mutableStateOf(Net.localIps()) }
    var peer by remember { mutableStateOf<String?>(null) }
    var level by remember { mutableFloatStateOf(0f) }
    var loss by remember { mutableIntStateOf(0) }
    var queued by remember { mutableIntStateOf(0) }
    var gain by remember { mutableFloatStateOf(Engine.micGain) }
    var mode by remember { mutableIntStateOf(prefs.getInt("jitterMode", 1)) }

    LaunchedEffect(Unit) {
        var n = 0
        while (true) {
            running = Engine.playerRunning
            muted = Engine.muted
            connected = running && System.currentTimeMillis() - Engine.lastRxMs < 1500
            peer = Engine.peer
            level = Engine.playLevel
            loss = Engine.lossPct
            queued = Engine.queuedFrames
            if (++n % 15 == 0) ips = Net.localIps()
            delay(120)
        }
    }

    fun start() = ContextCompat.startForegroundService(ctx, Intent(ctx, PlayerService::class.java))
    val notif = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { start() }

    val modes = listOf("Cepat" to 2, "Seimbang" to 4, "Stabil" to 8)

    Column(Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
        TopBar("HP Player", onBack)

        SectionTitle("Alamat HP ini")
        AppCard {
            Text(
                if (ips.isEmpty()) "Tidak ada jaringan WiFi" else ips.joinToString("\n"),
                style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold,
            )
            Text(
                "HP Mic akan menemukan HP ini otomatis. Jika tidak muncul, ketik alamat di atas di HP Mic.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp),
            )
        }

        Spacer(Modifier.height(16.dp))
        BigButton(if (running) "Berhenti" else "Mulai menerima suara", running) {
            if (running) ctx.stopService(Intent(ctx, PlayerService::class.java))
            else if (Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) notif.launch(Manifest.permission.POST_NOTIFICATIONS)
            else start()
        }
        Spacer(Modifier.height(12.dp))
        when {
            !running -> StatusLine(Idle, "Belum aktif")
            connected -> StatusLine(Good, "Menerima suara dari ${peer ?: "HP Mic"}")
            else -> StatusLine(Warn, "Menunggu HP Mic…")
        }

        SectionTitle("Suara mic")
        AppCard {
            if (muted) {
                Text(
                    "MIC DIBISUKAN. Suara penyanyi tidak diputar.",
                    color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
            }
            Text("Volume mic: ${(gain * 100).toInt()}%", style = MaterialTheme.typography.bodyMedium)
            Slider(
                value = gain, onValueChange = { gain = it; Engine.micGain = it; prefs.edit().putFloat("vol", it).apply() },
                valueRange = 0f..2f,
            )
            Meter(level)
            Spacer(Modifier.height(12.dp))
            OutlinedButton(
                onClick = { Engine.changeMuted(!Engine.muted); muted = Engine.muted },
                modifier = Modifier.fillMaxWidth(),
            ) { Text(if (muted) "🔊 Nyalakan mic kembali" else "🔇 Bisukan mic") }
        }

        SectionTitle("Mode latensi")
        AppCard {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                modes.forEachIndexed { i, (name, frames) ->
                    FilterChip(selected = mode == i, onClick = {
                        mode = i; Engine.jitterPrime = frames; prefs.edit().putInt("jitterMode", i).apply()
                    }, label = { Text(name) })
                }
            }
            Text(
                "Cepat: jeda paling kecil, tapi bisa putus-putus jika WiFi ramai. Stabil: lebih mulus, jeda sedikit lebih besar.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp),
            )
            if (running) {
                Text(
                    "Buffer: ${queued * 10} ms · paket hilang: $loss%",
                    style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp),
                )
            }
        }

        SectionTitle("Saran")
        AppCard {
            Text("• Setelah menekan Mulai, buka YouTube dan putar lagu seperti biasa.", style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(6.dp))
            Text("• Sambungkan HP ke speaker dengan kabel agar jeda sekecil mungkin. Bluetooth menambah 150-300 ms.", style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(6.dp))
            Text("• Volume lagu diatur dengan tombol volume HP, volume mic di layar ini.", style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(6.dp))
            Text("• Biarkan layar menyala saat YouTube diputar, atau lagu akan berhenti.", style = MaterialTheme.typography.bodyMedium)
        }
        Spacer(Modifier.height(24.dp))
    }
}
