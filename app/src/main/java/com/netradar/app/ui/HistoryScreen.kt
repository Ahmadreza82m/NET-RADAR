package com.netradar.app.ui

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
            LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 16.dp)) {
                items(items) { item -> HistoryCard(item) }
            }
        }
    }
}

@Composable
private fun HistoryCard(item: SpeedTestResult) {
    val date = remember(item.testedAt) { SimpleDateFormat("yyyy/MM/dd  HH:mm", Locale.getDefault()).format(Date(item.testedAt)) }
    Surface(color = Panel, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(15.dp)) {
            Text(date, color = Muted, fontSize = 10.sp)
            Text("سرور: ${item.serverLocation}", color = Muted, fontSize = 9.sp)
            Spacer(Modifier.height(11.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                HistoryValue("دانلود", item.downloadMbps, "Mbps")
                HistoryValue("آپلود", item.uploadMbps, "Mbps")
                HistoryValue("RTT پایه", item.pingMs, "ms")
                HistoryValue("جیتر", item.jitterMs, "ms")
            }
            Spacer(Modifier.height(12.dp))
            HorizontalDivider(color = Color(0xFF29394E))
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                HistoryValue("تأخیر زیر بار دانلود", item.downloadLatencyMs, "ms")
                HistoryValue("تأخیر زیر بار آپلود", item.uploadLatencyMs, "ms")
                HistoryValue("افزایش دانلود", item.downloadBufferbloatMs, "ms")
                HistoryValue("افزایش آپلود", item.uploadBufferbloatMs, "ms")
            }
        }
    }
}

@Composable
private fun HistoryValue(label: String, value: Double, unit: String) {
    Column {
        Text(label, color = Muted, fontSize = 9.sp)
        Spacer(Modifier.height(4.dp))
        Text("%.1f".format(value), color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        Text(unit, color = Muted, fontSize = 8.sp)
    }
}
