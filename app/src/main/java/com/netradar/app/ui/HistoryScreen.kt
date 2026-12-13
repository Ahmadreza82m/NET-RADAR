package com.netradar.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import com.netradar.app.data.SpeedTestHistoryStore
import com.netradar.app.data.SpeedTestResult
import com.netradar.app.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HistoryScreen() {
    val context = LocalContext.current
    var items by remember { mutableStateOf<List<SpeedTestResult>>(emptyList()) }
    var loaded by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        items = withContext(Dispatchers.IO) { SpeedTestHistoryStore(context).use { it.recent() } }
        loaded = true
    }
    Column(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 20.dp).padding(top = 22.dp)) {
        Text("PERFORMANCE LOG", color = Cyan, fontSize = 10.sp, letterSpacing = 2.sp)
        Text("تاریخچه عملکرد", color = TextPrimary, fontSize = 23.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(18.dp))
        if (items.isEmpty()) {
            Column(Modifier.fillMaxWidth().weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Icon(Icons.Rounded.History, null, tint = Muted, modifier = Modifier.size(42.dp))
                Spacer(Modifier.height(12.dp))
                Text(if (loaded) "هنوز تستی ثبت نشده" else "در حال بارگذاری…", color = TextPrimary, fontWeight = FontWeight.SemiBold)
                Text("پس از اولین تست، نتایج اینجا ذخیره می‌شوند.", color = Muted, fontSize = 11.sp)
            }
        } else {
            HistoryTrendCard(items.take(7).reversed())
            Spacer(Modifier.height(12.dp))
            LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 16.dp)) {
                items(items) { item -> HistoryCard(item) }
            }
        }
    }
}

@Composable
private fun HistoryTrendCard(data: List<SpeedTestResult>) {
    val average = data.map { it.downloadMbps }.average().takeIf { it.isFinite() } ?: 0.0
    val maximum = (data.maxOfOrNull { it.downloadMbps } ?: 0.0).coerceAtLeast(1.0)
    Surface(color = Panel, shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(15.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("روند سرعت دانلود", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Text("آخرین ${data.size} تست ثبت‌شده", color = Muted, fontSize = 9.sp)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("%.1f".format(average), color = Cyan, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                    Text("میانگین Mbps", color = Muted, fontSize = 9.sp)
                }
            }
            Spacer(Modifier.height(12.dp))
            Canvas(Modifier.fillMaxWidth().height(104.dp)) {
                val left = 5.dp.toPx()
                val right = size.width - 5.dp.toPx()
                val top = 7.dp.toPx()
                val bottom = size.height - 7.dp.toPx()
                for (line in 0..3) {
                    val y = top + (bottom - top) * line / 3f
                    drawLine(Color(0xFF29394E), Offset(left, y), Offset(right, y), strokeWidth = 1.dp.toPx())
                }
                if (data.isNotEmpty()) {
                    val path = Path()
                    val points = data.mapIndexed { index, item ->
                        val x = if (data.size == 1) (left + right) / 2f else left + (right - left) * index / (data.size - 1).toFloat()
                        val y = bottom - (bottom - top) * (item.downloadMbps / maximum).toFloat().coerceIn(0f, 1f)
                        Offset(x, y)
                    }
                    points.forEachIndexed { index, point ->
                        if (index == 0) path.moveTo(point.x, point.y) else path.lineTo(point.x, point.y)
                    }
                    drawPath(path, color = Cyan, style = Stroke(width = 2.5.dp.toPx()))
                    points.forEach { point ->
                        drawCircle(Color(0xFF0D1A2C), radius = 5.dp.toPx(), center = point)
                        drawCircle(Cyan, radius = 3.dp.toPx(), center = point)
                    }
                }
            }
        }
    }
}

private fun formatHistoryBytes(bytes: Long): String {
    val mb = bytes / 1_000_000.0
    return if (mb >= 1.0) "%.1f MB".format(mb) else "%.0f KB".format(bytes / 1_000.0)
}

@Composable
private fun HistoryCard(item: SpeedTestResult) {
    val date = remember(item.testedAt) { SimpleDateFormat("yyyy/MM/dd  HH:mm", Locale.getDefault()).format(Date(item.testedAt)) }
    Surface(color = Panel, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(15.dp)) {
            Text(date, color = Muted, fontSize = 10.sp)
            Text("سرور: ${item.serverLocation}${item.serverHost.takeIf { it.isNotBlank() }?.let { " • $it" } ?: ""}", color = Muted, fontSize = 9.sp)
            Text("حجم تست: ${formatHistoryBytes(item.downloadBytes + item.uploadBytes)}", color = Muted, fontSize = 9.sp)
            if (item.uploadMetricSource == "client-estimate") Text("آپلود: تخمین سمت دستگاه", color = Warning, fontSize = 9.sp)
            Spacer(Modifier.height(11.dp))
            Row(Modifier.fillMaxWidth()) {
                HistoryValue("دانلود", item.downloadMbps, "Mbps", Modifier.weight(1f))
                HistoryValue("آپلود", item.uploadMbps, "Mbps", Modifier.weight(1f))
                HistoryValue("RTT پایه", item.pingMs.takeIf { it > 0.0 } ?: -1.0, "ms", Modifier.weight(1f))
                HistoryValue("جیتر", item.jitterMs.takeIf { it > 0.0 } ?: -1.0, "ms", Modifier.weight(1f))
            }
            Spacer(Modifier.height(12.dp))
            HorizontalDivider(color = Color(0xFF29394E))
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth()) {
                HistoryValue("تأخیر زیر بار دانلود", item.downloadLatencyMs.takeIf { it > 0.0 } ?: -1.0, "ms", Modifier.weight(1f))
                HistoryValue("تأخیر زیر بار آپلود", item.uploadLatencyMs.takeIf { it > 0.0 } ?: -1.0, "ms", Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth()) {
                HistoryValue("افزایش دانلود", if (item.pingMs > 0.0) item.downloadBufferbloatMs else -1.0, "ms", Modifier.weight(1f))
                HistoryValue("افزایش آپلود", if (item.pingMs > 0.0) item.uploadBufferbloatMs else -1.0, "ms", Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
            HistoryValue("بازارسال TCP", item.tcpRetransmissionPct, "%", Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun HistoryValue(label: String, value: Double, unit: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(label, color = Muted, fontSize = 9.sp, maxLines = 2, lineHeight = 11.sp)
        Spacer(Modifier.height(4.dp))
        Text(if (value < 0.0) "—" else "%.1f".format(value), color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        Text(unit, color = Muted, fontSize = 8.sp)
    }
}
