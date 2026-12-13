package com.netradar.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.netradar.app.data.SpeedTestHistoryStore
import com.netradar.app.data.SpeedTestResult
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.netradar.app.data.NetworkSnapshot
import com.netradar.app.ui.theme.*

private enum class Destination(val title: String) {
    HOME("نمای کلی"), TEST("تست سرعت"), EVENTS("اختلالات"), HISTORY("عملکرد"), SETTINGS("تنظیمات")
}

@Composable
fun NetradarApp(network: NetworkSnapshot) {
    var selected by remember { mutableStateOf(Destination.HOME) }
    Scaffold(
        containerColor = Ink,
        bottomBar = {
            NavigationBar(modifier = Modifier.navigationBarsPadding(), containerColor = Color(0xFF0D1727), tonalElevation = 0.dp) {
                val items = listOf(
                    Destination.HOME to Icons.Rounded.Radar,
                    Destination.TEST to Icons.Rounded.Speed,
                    Destination.EVENTS to Icons.Rounded.Public,
                    Destination.HISTORY to Icons.Rounded.Timeline,
                    Destination.SETTINGS to Icons.Rounded.Settings
                )
                items.forEach { (destination, icon) ->
                    NavigationBarItem(
                        selected = selected == destination,
                        onClick = { selected = destination },
                        icon = { Icon(icon, contentDescription = destination.title) },
                        label = { Text(destination.title, fontSize = 10.sp) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = Cyan, selectedTextColor = Cyan,
                            indicatorColor = Color(0xFF18364A), unselectedIconColor = Muted,
                            unselectedTextColor = Muted
                        )
                    )
                }
            }
        }
    ) { padding ->
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF0D1A2C), Ink))).padding(padding)) {
            AnimatedContent(targetState = selected, label = "tabTransition") { destination ->
                when (destination) {
                    Destination.HOME -> Dashboard(network, onOpenTest = { selected = Destination.TEST }, onOpenSettings = { selected = Destination.SETTINGS }, onOpenNetworkCenter = { selected = Destination.EVENTS })
                    Destination.TEST -> SpeedTestScreen()
                    Destination.EVENTS -> NetworkCenterScreen(network)
                    Destination.HISTORY -> HistoryScreen()
                    Destination.SETTINGS -> SettingsScreen()
                }
            }
        }
    }
}

@Composable
private fun Dashboard(network: NetworkSnapshot, onOpenTest: () -> Unit, onOpenSettings: () -> Unit, onOpenNetworkCenter: () -> Unit) {
    val context = LocalContext.current
    var latest by remember { mutableStateOf<SpeedTestResult?>(null) }
    var latestLoaded by remember { mutableStateOf(false) }
    var latestLoadError by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        try {
            latest = withContext(Dispatchers.IO) { SpeedTestHistoryStore(context).use { it.recent(1).firstOrNull() } }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            latestLoadError = e.message ?: "خواندن آخرین نتیجه ناموفق بود."
        } finally {
            latestLoaded = true
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(horizontal = 20.dp).padding(top = 18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(color = PanelRaised, shape = RoundedCornerShape(14.dp), modifier = Modifier.size(42.dp)) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Radar, null, tint = Cyan, modifier = Modifier.size(25.dp))
                    }
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("NETRADAR", color = TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.5.sp, maxLines = 1)
                    Text("NETWORK INTELLIGENCE", color = Muted, fontSize = 8.sp, letterSpacing = 1.4.sp, maxLines = 1)
                }
            }
            val connectionColor = if (network.validated) Good else if (network.connected) Warning else Danger
            Surface(shape = RoundedCornerShape(50), color = connectionColor.copy(alpha = 0.13f)) {
                Row(Modifier.padding(horizontal = 11.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(7.dp).background(connectionColor, RoundedCornerShape(50)))
                    Spacer(Modifier.width(7.dp))
                    Text(if (network.validated) "آنلاین" else if (network.connected) "محدود" else "آفلاین", color = TextPrimary, fontSize = 11.sp)
                }
            }
            IconButton(onClick = onOpenSettings) {
                Icon(Icons.Rounded.Settings, contentDescription = "تنظیمات", tint = Muted)
            }
        }
        Spacer(Modifier.height(24.dp))
        Text("وضعیت اتصال", color = Muted, fontSize = 12.sp)
        Spacer(Modifier.height(10.dp))
        Surface(color = Panel, shape = RoundedCornerShape(24.dp), modifier = Modifier.fillMaxWidth().clickable { onOpenNetworkCenter() }) {
            Column(Modifier.padding(18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(color = Color(0xFF1B3448), shape = RoundedCornerShape(14.dp), modifier = Modifier.size(46.dp)) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(if (network.connected) Icons.Rounded.Wifi else Icons.Rounded.WifiOff, null, tint = Cyan, modifier = Modifier.size(24.dp))
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(network.label, color = TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                        Text(if (network.validated) "دسترسی اینترنت تأیید شده" else if (network.connected) "اتصال برقرار؛ اینترنت تأیید نشده" else "هیچ شبکه فعالی شناسایی نشد", color = Muted, fontSize = 11.sp)
                    }
                    Icon(Icons.Rounded.ChevronLeft, null, tint = Muted)
                }
                Spacer(Modifier.height(18.dp))
                HorizontalDivider(color = Color(0xFF26364B))
                Spacer(Modifier.height(14.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Metric("نوع شبکه", network.label)
                    Metric("وضعیت اینترنت", if (network.validated) "تأییدشده" else "نامشخص")
                    Metric("نوع تعرفه", if (network.metered) "حساب‌شده" else "نامحدود")
                }
            }
        }
        Spacer(Modifier.height(22.dp))
        Text("نمای کلی عملکرد", color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            QuickMetric("دانلود", latest?.downloadMbps?.takeIf { it.isFinite() && it >= 0.0 }?.let { "%.1f".format(it) } ?: "—", "Mbps", Icons.Rounded.Download, Modifier.weight(1f))
            QuickMetric("آپلود", latest?.uploadMbps?.takeIf { it.isFinite() && it >= 0.0 }?.let { "%.1f".format(it) } ?: "—", "Mbps", Icons.Rounded.Upload, Modifier.weight(1f))
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            QuickMetric("تأخیر", latest?.pingMs?.takeIf { it.isFinite() && it > 0.0 }?.let { "%.0f".format(it) } ?: "—", "ms", Icons.Rounded.Timer, Modifier.weight(1f))
            QuickMetric("نوسان", latest?.jitterMs?.takeIf { it.isFinite() && it >= 0.0 }?.let { "%.1f".format(it) } ?: "—", "ms", Icons.Rounded.Waves, Modifier.weight(1f))
        }
        Spacer(Modifier.height(22.dp))
        Surface(color = Color(0xFF112B3A), shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth().clickable { onOpenTest() }) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Insights, null, tint = Cyan, modifier = Modifier.size(25.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("شروع بررسی شبکه", color = TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    Text("تست سرعت و کیفیت اتصال را اجرا کنید.", color = Muted, fontSize = 11.sp)
                }
                Icon(Icons.Rounded.ArrowBack, null, tint = Cyan)
            }
        }
        Spacer(Modifier.height(20.dp))
        Text(latestLoadError ?: if (!latestLoaded) "در حال بارگذاری تاریخچه…" else if (latest == null) "هنوز تستی ثبت نشده است" else "آخرین نتیجه ذخیره‌شده نمایش داده می‌شود", color = if (latestLoadError != null) Warning else Color(0xFF63758D), fontSize = 10.sp, modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 10.dp))
    }
}

@Composable
private fun Metric(label: String, value: String) {
    Column {
        Text(label, color = Muted, fontSize = 10.sp)
        Spacer(Modifier.height(4.dp))
        Text(value, color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun QuickMetric(title: String, value: String, unit: String, icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier) {
    Surface(modifier, color = Panel, shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.padding(15.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, null, tint = Cyan, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(7.dp))
                Text(title, color = Muted, fontSize = 11.sp)
            }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(value, color = TextPrimary, fontSize = 25.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(5.dp))
                Text(unit, color = Muted, fontSize = 10.sp, modifier = Modifier.padding(bottom = 4.dp))
            }
        }
    }
}
