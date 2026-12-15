package com.netradar.app.ui

import android.content.Context
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.netradar.app.ui.theme.*
import org.json.JSONObject

private data class RegionalShape(val code: String, val name: String, val paths: List<List<Pair<Float, Float>>>)

@Composable
fun RegionalOutageMap(showSignal: Boolean, eventCount: Int, dataComplete: Boolean) {
    val context = LocalContext.current
    val regions = remember(context) { loadRegionalShapes(context) }
    val transition = rememberInfiniteTransition(label = "mapPulse")
    val pulse by transition.animateFloat(
        initialValue = 8f,
        targetValue = 19f,
        animationSpec = infiniteRepeatable(tween(1500), RepeatMode.Reverse),
        label = "mapPulseRadius"
    )

    Surface(color = Color(0xFF101D30), shape = RoundedCornerShape(22.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(15.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("REGIONAL NETWORK MAP", color = Cyan, fontSize = 9.sp, letterSpacing = 1.7.sp)
                    Text("نقشه منطقه‌ای شبکه", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
                Surface(color = Color(0xFF183246), shape = RoundedCornerShape(30.dp)) {
                    Text("نقشه آفلاین", color = Cyan, fontSize = 9.sp, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                }
            }
            Spacer(Modifier.height(12.dp))
            Canvas(
                Modifier.fillMaxWidth().height(205.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Brush.linearGradient(listOf(Color(0xFF0B1728), Color(0xFF142A3D))))
            ) {
                drawRect(Brush.linearGradient(listOf(Color(0xFF0B1728), Color(0xFF142A3D))))
                val mapHeight = size.height * 0.88f
                val mapWidth = mapHeight * 1.06f
                val left = (size.width - mapWidth) / 2f
                val top = (size.height - mapHeight) / 2f
                val right = left + mapWidth
                val bottom = top + mapHeight

                for (i in 1..4) {
                    val x = left + mapWidth * i / 5f
                    val y = top + mapHeight * i / 5f
                    drawLine(Color(0x183B617E), Offset(x, top), Offset(x, bottom), strokeWidth = 1.dp.toPx())
                    drawLine(Color(0x183B617E), Offset(left, y), Offset(right, y), strokeWidth = 1.dp.toPx())
                }

                regions.forEach { region ->
                    region.paths.forEach { points ->
                        if (points.size >= 3) {
                            val path = Path()
                            points.forEachIndexed { index, point ->
                                val x = left + point.first * mapWidth
                                val y = top + point.second * mapHeight
                                if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
                            }
                            path.close()
                            if (region.code == "IR") {
                                drawPath(path, brush = Brush.linearGradient(listOf(Color(0xFF1C5264), Color(0xFF18364E))))
                                drawPath(path, color = Cyan.copy(alpha = 0.82f), style = Stroke(width = 1.6.dp.toPx()))
                            } else {
                                drawPath(path, color = Color(0xFF14283C))
                                drawPath(path, color = Color(0xFF3B536B), style = Stroke(width = 0.85.dp.toPx()))
                            }
                        }
                    }
                }

                val iranX = left + ((53.688 - 42.0) / 25.0).toFloat() * mapWidth
                val iranY = top + ((42.0 - 32.4279) / 20.0).toFloat() * mapHeight
                val center = Offset(iranX, iranY)
                if (showSignal) {
                    drawCircle(Warning.copy(alpha = 0.12f), radius = pulse.dp.toPx(), center = center)
                    drawCircle(Warning.copy(alpha = 0.45f), radius = pulse.dp.toPx(), center = center, style = Stroke(width = 1.dp.toPx()))
                    drawCircle(Warning, radius = 4.dp.toPx(), center = center)
                } else {
                    drawCircle(Cyan.copy(alpha = 0.2f), radius = 10.dp.toPx(), center = center)
                    drawCircle(Cyan, radius = 3.dp.toPx(), center = center)
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Public, null, tint = Cyan, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    when {
                        showSignal -> "$eventCount رویداد/هشدار در منابع دریافت‌شده"
                        dataComplete -> "در داده‌های دریافت‌شده نشانگر هشدار ثبت نشده است"
                        else -> "داده‌های عمومی کامل دریافت نشده‌اند"
                    },
                    color = TextPrimary, fontSize = 10.sp, modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(4.dp))
            Text("نشانگر فقط مرکز تقریبی ایران را مشخص می‌کند؛ داده‌های IODA در این نما دقت کشوری دارند، نه شهری.", color = Muted, fontSize = 9.sp, lineHeight = 14.sp)
        }
    }
}

private fun loadRegionalShapes(context: Context): List<RegionalShape> = runCatching {
    val json = context.assets.open("west_asia_boundaries.json").bufferedReader().use { it.readText() }
    val root = JSONObject(json)
    val array = root.getJSONArray("regions")
    buildList {
        for (i in 0 until array.length()) {
            val region = array.getJSONObject(i)
            val pathsJson = region.getJSONArray("paths")
            val paths = buildList {
                for (p in 0 until pathsJson.length()) {
                    val pointsJson = pathsJson.getJSONArray(p)
                    val points = buildList {
                        for (j in 0 until pointsJson.length()) {
                            val point = pointsJson.getJSONArray(j)
                            add(point.getDouble(0).toFloat() to point.getDouble(1).toFloat())
                        }
                    }
                    add(points)
                }
            }
            add(RegionalShape(region.getString("code"), region.getString("name"), paths))
        }
    }
}.getOrDefault(emptyList())
