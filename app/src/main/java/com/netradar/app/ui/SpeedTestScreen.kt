package com.netradar.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.netradar.app.data.SpeedTestEngine
import com.netradar.app.data.SpeedTestResult
import com.netradar.app.data.SpeedTestHistoryStore
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.netradar.app.ui.theme.*
import kotlinx.coroutines.launch

@Composable
fun SpeedTestScreen() {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var running by remember { mutableStateOf(false) }
    var stage by remember { mutableStateOf("آماده اندازه‌گیری") }
    var result by remember { mutableStateOf<SpeedTestResult?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    Column(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 22.dp).padding(top = 22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("SPEED INTELLIGENCE", color = Cyan, fontSize = 10.sp, letterSpacing = 2.sp)
                Text("تست هوشمند سرعت", color = TextPrimary, fontSize = 23.sp, fontWeight = FontWeight.Bold)
            }
            Icon(Icons.Rounded.Speed, null, tint = Cyan, modifier = Modifier.size(30.dp))
        }
        Spacer(Modifier.height(32.dp))
        Surface(color = Panel, shape = RoundedCornerShape(28.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.size(220.dp)) {
                    CircularProgressIndicator(progress = { if (running) 0.72f else 1f }, modifier = Modifier.fillMaxSize(), color = Cyan, trackColor = Color(0xFF26364B), strokeWidth = 9.dp)
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Rounded.NetworkCheck, null, tint = Cyan, modifier = Modifier.size(27.dp))
                        Spacer(Modifier.height(8.dp))
                        Text(result?.downloadMbps?.let { "%.1f".format(it) } ?: "—", color = TextPrimary, fontSize = 39.sp, fontWeight = FontWeight.Bold)
                        Text("Mbps دانلود", color = Muted, fontSize = 12.sp)
                    }
                }
                Spacer(Modifier.height(16.dp))
                Text(stage, color = if (error == null) Muted else Danger, fontSize = 12.sp)
                Spacer(Modifier.height(18.dp))
                Button(onClick = {
                    if (!running) {
                        running = true; error = null; result = null
                        scope.launch {
                            try {
                                val completed = SpeedTestEngine().run { stage = it }
                                withContext(Dispatchers.IO) { SpeedTestHistoryStore(context).use { it.save(completed) } }
                                result = completed
                                stage = "اندازه‌گیری کامل شد"
                            } catch (e: Exception) {
                                error = e.message ?: "خطا در اجرای تست"
                                stage = "تست کامل نشد"
                            } finally { running = false }
                        }
                    }
                }, enabled = !running, colors = ButtonDefaults.buttonColors(containerColor = Cyan, contentColor = Ink), shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth().height(52.dp)) {
                    Text(if (running) "در حال آزمایش…" else "شروع تست سرعت", fontWeight = FontWeight.Bold)
                }
                if (error != null) {
                    Spacer(Modifier.height(10.dp))
                    Text(error!!, color = Danger, fontSize = 11.sp)
                }
            }
        }
        Spacer(Modifier.height(18.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ResultTile("آپلود", result?.uploadMbps?.let { "%.1f".format(it) } ?: "—", "Mbps", Modifier.weight(1f))
            ResultTile("پینگ", result?.pingMs?.let { "%.0f".format(it) } ?: "—", "ms", Modifier.weight(1f))
            ResultTile("جیتر", result?.jitterMs?.let { "%.1f".format(it) } ?: "—", "ms", Modifier.weight(1f))
        }
        Spacer(Modifier.height(16.dp))
        Surface(color = Color(0xFF12283A), shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
            Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Info, null, tint = Cyan)
                Spacer(Modifier.width(10.dp))
                Text("تست از سرور عمومی Cloudflare استفاده می‌کند؛ نتیجه به مسیر شبکه و ظرفیت سرور وابسته است.", color = Muted, fontSize = 10.sp)
            }
        }
    }
}

@Composable
private fun ResultTile(title: String, value: String, unit: String, modifier: Modifier) {
    Surface(modifier, color = Panel, shape = RoundedCornerShape(17.dp)) {
        Column(Modifier.padding(13.dp)) {
            Text(title, color = Muted, fontSize = 10.sp)
            Spacer(Modifier.height(7.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(value, color = TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(3.dp))
                Text(unit, color = Muted, fontSize = 9.sp, modifier = Modifier.padding(bottom = 3.dp))
            }
        }
    }
}
