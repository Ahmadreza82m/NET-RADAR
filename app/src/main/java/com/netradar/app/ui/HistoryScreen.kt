package com.netradar.app.ui

import androidx.compose.foundation.background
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
import kotlinx.coroutines.CancellationException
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
    var loadError by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        try {
            items = withContext(Dispatchers.IO) { SpeedTestHistoryStore(context).use { it.recent() } }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            loadError = e.message ?: "خواندن تاریخچه ناموفق بود."
        } finally {
            loaded = true
        }
    }
    Column(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 20.dp).padding(top = 22.dp)) {
        Text("PERFORMANCE LOG", color = Cyan, fontSize = 10.sp, letterSpacing = 2.sp)
        Text("تاریخچه عملکرد", color = TextPrimary, fontSize = 23.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(18.dp))
        if (items.isEmpty()) {
            Column(Modifier.fillMaxWidth().weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Icon(Icons.Rounded.History, null, tint = Muted, modifier = Modifier.size(42.dp))
                Spacer(Modifier.height(12.dp))
                Text(loadError ?: if (loaded) "هنوز تستی ثبت نشده" else "در حال بارگذاری…", color = if (loadError != null) Warning else TextPrimary, fontWeight = FontWeight.SemiBold)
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
    val downloadValues = data.map { it.downloadMbps }.filter { it.isFinite() && it >= 0.0 }
    val uploadValues = data.map { it.uploadMbps }.filter { it.isFinite() && it >= 0.0 }
    val averageDownload = downloadValues.average().takeIf { downloadValues.isNotEmpty() && it.isFinite() }
    val averageUpload = uploadValues.average().takeIf { uploadValues.isNotEmpty() && it.isFinite() }
    val maximum = (downloadValues + uploadValues).maxOrNull()?.coerceAtLeast(1.0) ?: 1.0
    Surface(color = Panel, shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(15.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("روند عملکرد اینترنت", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Text("آخرین ${data.size} تست ثبت‌شده", color = Muted, fontSize = 9.sp)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(averageDownload?.let { "↓ %.1f".format(it) } ?: "↓ —", color = Cyan, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Text(averageUpload?.let { "↑ %.1f Mbps".format(it) } ?: "↑ — Mbps", color = Blue, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            Spacer(Modifier.height(9.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(7.dp).background(Cyan, RoundedCornerShape(50)))
                    Spacer(Modifier.width(5.dp))
                    Text("دانلود", color = Muted, fontSize = 9.sp)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(7.dp).background(Blue, RoundedCornerShape(50)))
                    Spacer(Modifier.width(5.dp))
                    Text("آپلود", color = Muted, fontSize = 9.sp)
                }
            }
            Spacer(Modifier.height(8.dp))
            Canvas(Modifier.fillMaxWidth().height(112.dp)) {
                val left = 5.dp.toPx()
                val right = size.width - 5.dp.toPx()
                val top = 7.dp.toPx()
                val bottom = size.height - 7.dp.toPx()
                for (line in 0..3) {
                    val y = top + (bottom - top) * line / 3f
                    drawLine(Color(0xFF29394E), Offset(left, y), Offset(right, y), strokeWidth = 1.dp.toPx())
                }
                fun makePath(selector: (SpeedTestResult) -> Double): Pair<Path, List<Offset>> {
                    val points = data.mapIndexed { index, item ->
                        val x = if (data.size == 1) (left + right) / 2f else left + (right - left) * index / (data.size - 1).toFloat()
                        val metric = selector(item).takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
                        val y = bottom - (bottom - top) * (metric / maximum).toFloat().coerceIn(0f, 1f)
                        Offset(x, y)
                    }
                    val path = Path()
                    points.forEachIndexed { index, point ->
                        if (index == 0) path.moveTo(point.x, point.y) else path.lineTo(point.x, point.y)
                    }
                    return path to points
                }
                val (downloadPath, downloadPoints) = makePath { it.downloadMbps }
                val (uploadPath, uploadPoints) = makePath { it.uploadMbps }
                if (downloadPoints.size >= 2) drawPath(downloadPath, color = Cyan, style = Stroke(width = 2.4.dp.toPx()))
                if (uploadPoints.size >= 2) drawPath(uploadPath, color = Blue, style = Stroke(width = 2.2.dp.toPx()))
                downloadPoints.forEach { drawCircle(Cyan, radius = 2.8.dp.toPx(), center = it) }
                uploadPoints.forEach { drawCircle(Blue, radius = 2.8.dp.toPx(), center = it) }
            }
        }
    }
}

private fun safeByteTotal(first: Long, second: Long): Long {\n    val a = first.coerceAtLeast(0L)\n    val b = second.coerceAtLeast(0L)\n    return if (Long.MAX_VALUE - a < b) Long.MAX_VALUE else a + b\n}\n\nprivate fun formatHistoryBytes(bytes: Long): String {
    val safeBytes = bytes.coerceAtLeast(0L)
    val mb = safeBytes / 1_000_000.0
    return if (mb >= 1.0) "%.1f MB".format(mb) else "%.0f KB".format(safeBytes / 1_000.0)
}

@Composable
private fun HistoryCard(item: SpeedTestResult) {
    val date = remember(item.testedAt) { SimpleDateFormat("yyyy/MM/dd  HH:mm", Locale.getDefault()).format(Date(item.testedAt)) }
    Surface(color = Panel, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(15.dp)) {
            Text(date, color = Muted, fontSize = 10.sp)
            Text("سرور: ${item.serverLocation}${item.serverHost.takeIf { it.isNotBlank() }?.let { " • $it" } ?: ""}", color = Muted, fontSize = 9.sp)
            Text("حجم تست: ${formatHistoryBytes(safeByteTotal(item.downloadBytes, item.uploadBytes))}", color = Muted, fontSize = 9.sp)
            if (item.uploadMetricSource == "client-estimate") Text("آپلود: تخمین سمت دستگاه", color = Warning, fontSize = 9.sp)
            Spacer(Modifier.height(11.dp))
            Row(Modifier.fillMaxWidth()) {
                HistoryValue("دانلود", item.downloadMbps, "Mbps", Modifier.weight(1f))
                HistoryValue("آپلود", item.uploadMbps, "Mbps", Modifier.weight(1f))
                HistoryValue("RTT پایه", item.pingMs.takeIf { it > 0.0 } ?: -1.0, "ms", Modifier.weight(1f))
                HistoryValue("جیتر", item.jitterMs.takeIf { it >= 0.0 } ?: -1.0, "ms", Modifier.weight(1f))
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
            Row(Modifier.fillMaxWidth()) {
                HistoryValue("نوسان دانلود", item.downloadVariationPct, "%", Modifier.weight(1f))
                HistoryValue("نوسان آپلود", item.uploadVariationPct, "%", Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
            HistoryValue("بازارسال TCP دانلود", item.tcpRetransmissionPct, "%", Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun HistoryValue(label: String, value: Double, unit: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(label, color = Muted, fontSize = 9.sp, maxLines = 2, lineHeight = 11.sp)
        Spacer(Modifier.height(4.dp))
        Text(if (!value.isFinite() || value < 0.0) "—" else "%.1f".format(value), color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        Text(unit, color = Muted, fontSize = 8.sp)
    }
}
