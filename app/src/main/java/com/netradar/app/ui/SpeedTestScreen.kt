package com.netradar.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.*
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.geometry.Offset
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.ceil
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.netradar.app.data.MlabNdt7Engine
import com.netradar.app.data.SpeedTestResult
import com.netradar.app.data.SpeedTestProgress
import com.netradar.app.data.SpeedDirection
import com.netradar.app.data.SpeedTestHistoryStore
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.netradar.app.ui.theme.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import kotlinx.coroutines.CancellationException

@Composable
fun SpeedTestScreen() {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var running by remember { mutableStateOf(false) }
    var stage by remember { mutableStateOf("آماده اندازه‌گیری") }
    var result by remember { mutableStateOf<SpeedTestResult?>(null) }

    var error by remember { mutableStateOf<String?>(null) }
    var saveWarning by remember { mutableStateOf<String?>(null) }
    var testJob by remember { mutableStateOf<Job?>(null) }
    var liveSamples by remember { mutableStateOf<List<SpeedTestProgress>>(emptyList()) }
    val currentSample = liveSamples.lastOrNull()?.takeIf { it.speedMbps.isFinite() && it.speedMbps >= 0.0 }
    val displaySpeed = (if (running) currentSample?.speedMbps else result?.downloadMbps)
        ?.takeIf { it.isFinite() && it >= 0.0 }
    val gaugeLabel = if (running && currentSample != null) {
        if (currentSample.direction == SpeedDirection.DOWNLOAD) "Mbps دانلود" else "Mbps آپلود"
    } else "Mbps دانلود"
    val gaugeMaximum = when {
        displaySpeed == null -> 500.0
        displaySpeed <= 50.0 -> 50.0
        displaySpeed <= 100.0 -> 100.0
        displaySpeed <= 250.0 -> 250.0
        displaySpeed <= 500.0 -> 500.0
        displaySpeed <= 1_000.0 -> 1_000.0
        displaySpeed <= 2_500.0 -> 2_500.0
        displaySpeed <= 5_000.0 -> 5_000.0
        else -> ceil(displaySpeed / 2_500.0) * 2_500.0
    }
    val gaugeProgress by animateFloatAsState(
        targetValue = ((displaySpeed ?: 0.0) / gaugeMaximum).toFloat().coerceIn(0f, 1f),
        animationSpec = tween(850), label = "speedGauge"
    )
    var showPrivacyConsent by remember { mutableStateOf(false) }
    var hasMlabConsent by remember { mutableStateOf(context.getSharedPreferences("netradar_privacy", 0).getBoolean("mlab_ndt7_consent", false)) }

    val runTest: () -> Unit = {
        if (!running) {
            running = true; error = null; saveWarning = null; result = null; liveSamples = emptyList()
            testJob = scope.launch {
                try {
                    val completed = MlabNdt7Engine.run(
                        onStage = { stage = it },
                        onProgress = { sample -> liveSamples = (liveSamples + sample).takeLast(120) }
                    )
                    result = completed
                    stage = "در حال ذخیره نتیجه…"
                    try {
                        withContext(Dispatchers.IO) { SpeedTestHistoryStore(context).use { it.save(completed) } }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (saveError: Exception) {
                        val detail = saveError.message ?: "خطای حافظه"
                        saveWarning = "تست انجام شد، اما ذخیره در تاریخچه ناموفق بود: $detail"
                    }
                    stage = "اندازه‌گیری کامل شد"
                } catch (e: CancellationException) {
                    stage = "تست متوقف شد"
                    throw e
                } catch (e: Exception) {
                    error = e.message ?: "خطا در اجرای تست"
                    stage = "تست کامل نشد"
                } finally {
                    running = false
                    testJob = null
                }
            }
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(horizontal = 22.dp).padding(top = 22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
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
                Box(contentAlignment = Alignment.Center, modifier = Modifier.size(230.dp)) {
                    Canvas(Modifier.fillMaxSize()) {
                        val stroke = 13.dp.toPx()
                        val radius = size.minDimension / 2f - stroke
                        drawArc(color = Color(0xFF26384F), startAngle = 135f, sweepAngle = 270f, useCenter = false, style = Stroke(stroke, cap = StrokeCap.Round))
                        drawArc(brush = Brush.sweepGradient(listOf(Cyan, Blue, Good, Cyan), center = center), startAngle = 135f, sweepAngle = 270f * gaugeProgress, useCenter = false, style = Stroke(stroke * 0.9f, cap = StrokeCap.Round))
                        for (i in 0..36) {
                            val angle = (135.0 + i * 7.5) * PI / 180.0
                            val inner = radius - if (i % 3 == 0) 9.dp.toPx() else 4.dp.toPx()
                            val outer = radius + 3.dp.toPx()
                            val color = if (i % 3 == 0) Color(0xFF718BA7) else Color(0xFF344A63)
                            drawLine(color, Offset(center.x + cos(angle).toFloat() * inner, center.y + sin(angle).toFloat() * inner), Offset(center.x + cos(angle).toFloat() * outer, center.y + sin(angle).toFloat() * outer), strokeWidth = if (i % 3 == 0) 1.6.dp.toPx() else 1.dp.toPx())
                        }
                        val needleAngle = (135.0 + 270.0 * gaugeProgress) * PI / 180.0
                        val needleEnd = Offset(
                            center.x + cos(needleAngle).toFloat() * radius * 0.72f,
                            center.y + sin(needleAngle).toFloat() * radius * 0.72f
                        )
                        drawLine(Cyan.copy(alpha = 0.18f), center, needleEnd, strokeWidth = 9.dp.toPx(), cap = StrokeCap.Round)
                        drawLine(Color(0xFFEAF3FF), center, needleEnd, strokeWidth = 2.5.dp.toPx(), cap = StrokeCap.Round)
                        drawCircle(Cyan.copy(alpha = 0.18f), radius = 11.dp.toPx(), center = center)
                        drawCircle(Cyan, radius = 5.dp.toPx(), center = center)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Rounded.NetworkCheck, null, tint = Cyan, modifier = Modifier.size(27.dp))
                        Spacer(Modifier.height(8.dp))
                        Text(displaySpeed?.let { "%.1f".format(it) } ?: "—", color = TextPrimary, fontSize = 39.sp, fontWeight = FontWeight.Bold)
                        Text(gaugeLabel, color = Muted, fontSize = 12.sp)
                        Spacer(Modifier.height(6.dp))
                        Text("۰                                      ${"%.0f".format(gaugeMaximum)} Mbps", color = Color(0xFF647A95), fontSize = 9.sp)
                    }
                }
                Spacer(Modifier.height(16.dp))
                Text(stage, color = if (error == null) Muted else Danger, fontSize = 12.sp)
                Spacer(Modifier.height(18.dp))
                Button(onClick = {
                    if (running) testJob?.cancel()
                    else if (hasMlabConsent) runTest() else showPrivacyConsent = true
                }, enabled = true, colors = ButtonDefaults.buttonColors(containerColor = if (running) Danger else Cyan, contentColor = if (running) TextPrimary else Ink), shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth().height(52.dp)) {
                    Text(if (running) "توقف تست" else "شروع تست سرعت", fontWeight = FontWeight.Bold)
                }
                if (error != null) {
                    Spacer(Modifier.height(10.dp))
                    Text(error!!, color = Danger, fontSize = 11.sp)
                }
                if (saveWarning != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(saveWarning!!, color = Warning, fontSize = 10.sp)
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        SpeedLiveChart(liveSamples, running)
        Spacer(Modifier.height(12.dp))
        if (result != null) {
            val totalBytes = safeDataByteTotal(result!!.downloadBytes, result!!.uploadBytes)
            Surface(color = Color(0xFF11283A), shape = RoundedCornerShape(15.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(13.dp)) {
                    Text("حجم داده آزمایشی", color = Muted, fontSize = 9.sp)
                    Spacer(Modifier.height(5.dp))
                    Text("دانلود ${formatDataVolume(result!!.downloadBytes)}  •  آپلود ${formatDataVolume(result!!.uploadBytes)}", color = TextPrimary, fontSize = 10.sp)
                    Text("مجموع ${formatDataVolume(totalBytes)}", color = Cyan, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.height(10.dp))
        }
        Text("سرور اندازه‌گیری: ${result?.serverLocation ?: "—"}${result?.serverHost?.takeIf { it.isNotBlank() }?.let { " • $it" } ?: ""}", color = Muted, fontSize = 10.sp, modifier = Modifier.fillMaxWidth())
        if (result?.uploadMetricSource == "client-estimate") {
            Text("توجه: سرور آمار نهایی آپلود را نفرستاد؛ عدد آپلود از سمت دستگاه تخمین زده شده است.", color = Warning, fontSize = 9.sp)
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ResultTile("آپلود", result?.uploadMbps?.takeIf { it.isFinite() && it >= 0.0 }?.let { "%.1f".format(it) } ?: "—", "Mbps", Modifier.weight(1f))
            ResultTile("RTT پایه", result?.pingMs?.takeIf { it.isFinite() && it > 0.0 }?.let { "%.0f".format(it) } ?: "—", "ms", Modifier.weight(1f))
            ResultTile("جیتر", result?.jitterMs?.takeIf { it.isFinite() && it >= 0.0 }?.let { "%.1f".format(it) } ?: "—", "ms", Modifier.weight(1f))
        }
        Spacer(Modifier.height(18.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("تأخیر هنگام بارگذاری", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            val deltas = listOfNotNull(
                result?.downloadBufferbloatMs?.takeIf { it >= 0.0 },
                result?.uploadBufferbloatMs?.takeIf { it >= 0.0 }
            )
            val delta = deltas.maxOrNull() ?: -1.0
            val grade = when {
                result == null || result.pingMs <= 0.0 || delta < 0.0 -> "—"
                delta < 15 -> "خوب"
                delta < 40 -> "متوسط"
                delta < 100 -> "بالا"
                else -> "بسیار بالا"
            }
            Text(if (grade == "—") "—" else "تخمینی • $grade", color = when (grade) { "خوب" -> Good; "متوسط" -> Cyan; "بالا" -> Warning; "بسیار بالا" -> Danger; else -> Muted }, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(9.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ResultTile("تأخیر دانلود", result?.downloadLatencyMs?.takeIf { it.isFinite() && it > 0.0 }?.let { "%.0f".format(it) } ?: "—", "ms", Modifier.weight(1f))
            ResultTile("تأخیر آپلود", result?.uploadLatencyMs?.takeIf { it.isFinite() && it > 0.0 }?.let { "%.0f".format(it) } ?: "—", "ms", Modifier.weight(1f))
        }
        Spacer(Modifier.height(8.dp))
        Text("افزایش تأخیر نسبت به RTT پایه: دانلود +${result?.takeIf { it.pingMs > 0.0 }?.downloadBufferbloatMs?.takeIf { it >= 0.0 }?.let { "%.0f".format(it) } ?: "—"} ms  •  آپلود +${result?.takeIf { it.pingMs > 0.0 }?.uploadBufferbloatMs?.takeIf { it >= 0.0 }?.let { "%.0f".format(it) } ?: "—"} ms", color = Muted, fontSize = 10.sp)
        Spacer(Modifier.height(10.dp))
        ResultTile("بازارسال TCP دانلود", result?.tcpRetransmissionPct?.takeIf { it.isFinite() && it >= 0.0 }?.let { "%.2f".format(it) } ?: "—", "%", Modifier.fillMaxWidth())
        Text("این نسبت از آمار TCP سرور محاسبه می‌شود و معادل اندازه‌گیری مستقیم Packet Loss نیست.", color = Muted, fontSize = 9.sp)
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ResultTile("نوسان دانلود", result?.downloadVariationPct?.takeIf { it.isFinite() && it >= 0.0 }?.let { "%.1f".format(it) } ?: "—", "%", Modifier.weight(1f))
            ResultTile("نوسان آپلود", result?.uploadVariationPct?.takeIf { it.isFinite() && it >= 0.0 }?.let { "%.1f".format(it) } ?: "—", "%", Modifier.weight(1f))
        }
        Text("درصد کمتر یعنی سرعت در طول همان تست یکنواخت‌تر بوده است؛ این شاخص تخمینی است.", color = Muted, fontSize = 9.sp)
        Spacer(Modifier.height(16.dp))
        Surface(color = Color(0xFF12283A), shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
            Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Info, null, tint = Cyan)
                Spacer(Modifier.width(10.dp))
                Text("NDT7 از یک اتصال TCP به نزدیک‌ترین سرور M-Lab استفاده می‌کند. سقف هر جهت ۲۵۰ مگابایت است؛ در سرعت‌های بالاتر از حدود ۲۰۰Mbps ممکن است سقف انتقال زودتر فعال شود؛ NDT7 تک‌اتصالی نیز ممکن است ظرفیت لینک‌های بسیار سریع را کامل نشان ندهد. داده فنی تست در مجموعه‌داده عمومی M-Lab ثبت می‌شود.", color = Muted, fontSize = 10.sp)
            }
        }
        if (hasMlabConsent) {
            TextButton(
                onClick = {
                    context.getSharedPreferences("netradar_privacy", 0).edit().remove("mlab_ndt7_consent").apply()
                    hasMlabConsent = false
                },
                modifier = Modifier.align(Alignment.CenterHorizontally)
            ) { Text("لغو رضایت اشتراک‌گذاری داده‌های تست", color = Muted, fontSize = 10.sp) }
        }
    }

    if (showPrivacyConsent) {
        AlertDialog(
            onDismissRequest = { showPrivacyConsent = false },
            containerColor = Panel,
            title = { Text("اطلاع‌رسانی حریم خصوصی", color = TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    Text(
                        "برای اجرای تست NDT7، سرورهای Measurement Lab (M-Lab) آدرس IP عمومی، زمان تست و داده‌های فنی اتصال را دریافت می‌کنند و نتایج را به‌صورت عمومی و ماندگار منتشر می‌کنند. حجم هر مسیر تست حداکثر حدود ۲۵۰ مگابایت محدود شده است (حداکثر حدود ۵۰۰ مگابایت برای دانلود و آپلود با هم). این تست فقط ترافیک آزمایشی تولید می‌کند و سابقه وب‌گردی، فایل‌ها یا محتوای شخصی شما را ارسال نمی‌کند.",
                        color = Muted, fontSize = 12.sp, lineHeight = 19.sp
                    )
                    TextButton(onClick = {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.measurementlab.net/privacy/")))
                    }) { Text("مطالعه سیاست حریم خصوصی M-Lab", color = Cyan) }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    context.getSharedPreferences("netradar_privacy", 0).edit().putBoolean("mlab_ndt7_consent", true).apply()
                    hasMlabConsent = true
                    showPrivacyConsent = false
                    runTest()
                }) { Text("می‌پذیرم و ادامه می‌دهم", color = Cyan) }
            },
            dismissButton = {
                TextButton(onClick = { showPrivacyConsent = false }) { Text("انصراف", color = Muted) }
            }
        )
    }
}

private fun safeDataByteTotal(downloadBytes: Long, uploadBytes: Long): Long {
    val download = downloadBytes.coerceAtLeast(0L)
    val upload = uploadBytes.coerceAtLeast(0L)
    return if (Long.MAX_VALUE - download < upload) Long.MAX_VALUE else download + upload
}

private fun formatDataVolume(bytes: Long): String {
    val megabytes = bytes.coerceAtLeast(0L) / 1_000_000.0
    return if (megabytes >= 1.0) "%.1f MB".format(megabytes) else "%.0f KB".format(bytes.coerceAtLeast(0L) / 1_000.0)
}

@Composable
private fun SpeedLiveChart(samples: List<SpeedTestProgress>, running: Boolean) {
    val downloadColor = Cyan
    val uploadColor = Blue
    val chartSamples = samples.filter { it.speedMbps.isFinite() && it.speedMbps >= 0.0 && it.elapsedMillis >= 0L }
    Surface(color = Panel, shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(15.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("LIVE THROUGHPUT", color = Cyan, fontSize = 9.sp, letterSpacing = 1.5.sp)
                    Text("نمودار زنده سرعت", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
                Text("${chartSamples.size} نمونه", color = Muted, fontSize = 9.sp)
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(7.dp).background(downloadColor, RoundedCornerShape(50)))
                    Spacer(Modifier.width(5.dp))
                    Text("دانلود", color = Muted, fontSize = 9.sp)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(7.dp).background(uploadColor, RoundedCornerShape(50)))
                    Spacer(Modifier.width(5.dp))
                    Text("آپلود", color = Muted, fontSize = 9.sp)
                }
            }
            Spacer(Modifier.height(8.dp))
            if (chartSamples.isEmpty()) {
                Box(Modifier.fillMaxWidth().height(104.dp), contentAlignment = Alignment.Center) {
                    Text(if (running) "در انتظار نمونه‌های اندازه‌گیری…" else "پس از اجرای تست، نمودار اینجا نمایش داده می‌شود.", color = Muted, fontSize = 10.sp)
                }
            } else {
                Canvas(Modifier.fillMaxWidth().height(120.dp)) {
                    val left = 5.dp.toPx()
                    val right = size.width - 5.dp.toPx()
                    val top = 7.dp.toPx()
                    val bottom = size.height - 7.dp.toPx()
                    val maxTime = (chartSamples.maxOfOrNull { it.elapsedMillis } ?: 1L).coerceAtLeast(1L).toFloat()
                    val maxSpeed = (chartSamples.maxOfOrNull { it.speedMbps } ?: 1.0).coerceAtLeast(1.0)
                    for (line in 0..3) {
                        val y = top + (bottom - top) * line / 3f
                        drawLine(Color(0xFF29394E), Offset(left, y), Offset(right, y), strokeWidth = 1.dp.toPx())
                    }
                    fun pathFor(direction: SpeedDirection): Pair<Path, List<Offset>> {
                        val series = chartSamples.filter { it.direction == direction }
                        val points = series.map { sample ->
                            val x = left + (right - left) * (sample.elapsedMillis / maxTime)
                            val y = bottom - (bottom - top) * (sample.speedMbps / maxSpeed).toFloat().coerceIn(0f, 1f)
                            Offset(x, y)
                        }
                        val path = Path()
                        points.forEachIndexed { index, point ->
                            if (index == 0) path.moveTo(point.x, point.y) else path.lineTo(point.x, point.y)
                        }
                        return path to points
                    }
                    val (downloadPath, downloadPoints) = pathFor(SpeedDirection.DOWNLOAD)
                    val (uploadPath, uploadPoints) = pathFor(SpeedDirection.UPLOAD)
                    if (downloadPoints.size >= 2) drawPath(downloadPath, color = downloadColor, style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round))
                    if (uploadPoints.size >= 2) drawPath(uploadPath, color = uploadColor, style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round))
                    downloadPoints.forEach { drawCircle(downloadColor, radius = 2.5.dp.toPx(), center = it) }
                    uploadPoints.forEach { drawCircle(uploadColor, radius = 2.5.dp.toPx(), center = it) }
                }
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
