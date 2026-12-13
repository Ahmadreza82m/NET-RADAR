package com.netradar.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import com.netradar.app.NetworkMonitoringService
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.netradar.app.data.*
import com.netradar.app.ui.theme.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class Quadruple<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

@Composable
fun NetworkCenterScreen(network: NetworkSnapshot) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val monitorPrefs = remember { context.getSharedPreferences(NetworkMonitoringService.PREFS, 0) }
    var monitorEnabled by remember { mutableStateOf(monitorPrefs.getBoolean(NetworkMonitoringService.KEY_ENABLED, false)) }
    var alertsEnabled by remember { mutableStateOf(monitorPrefs.getBoolean(NetworkMonitoringService.KEY_ALERTS_ENABLED, true)) }
    var monitorMessage by remember { mutableStateOf<String?>(null) }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        // Android allows foreground monitoring without POST_NOTIFICATIONS; only
        // drawer visibility of notifications is affected by the permission.
        ContextCompat.startForegroundService(context, Intent(context, NetworkMonitoringService::class.java))
        monitorPrefs.edit().putBoolean(NetworkMonitoringService.KEY_ENABLED, true).apply()
        monitorEnabled = true
        monitorMessage = if (granted) null else "پایش فعال است؛ چون اجازه اعلان داده نشد، هشدارها ممکن است در نوار اعلان نمایش داده نشوند."
    }
    val activateMonitor: () -> Unit = {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            ContextCompat.startForegroundService(context, Intent(context, NetworkMonitoringService::class.java))
            monitorPrefs.edit().putBoolean(NetworkMonitoringService.KEY_ENABLED, true).apply()
            monitorEnabled = true
            monitorMessage = null
        }
    }
    var probes by remember { mutableStateOf<List<ProbeResult>>(emptyList()) }
    var events by remember { mutableStateOf<List<NetworkEvent>>(emptyList()) }
    var eventsLoaded by remember { mutableStateOf(false) }
    var eventsError by remember { mutableStateOf<String?>(null) }
    var eventsLoadJob by remember { mutableStateOf<Job?>(null) }
    var checking by remember { mutableStateOf(false) }
    var checkedAt by remember { mutableStateOf<Long?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var outageFeed by remember { mutableStateOf<OutageFeedState?>(null) }
    var networkAlertFeed by remember { mutableStateOf<NetworkAlertFeedState?>(null) }
    var loadingOutages by remember { mutableStateOf(false) }
    val publicEventCount = (outageFeed as? OutageFeedState.Loaded)?.events?.size ?: 0
    val operatorAlertCount = (networkAlertFeed as? NetworkAlertFeedState.Loaded)?.alerts?.count { it.level == "warning" || it.level == "critical" } ?: 0
    val totalPublicSignals = publicEventCount + operatorAlertCount
    val publicDataComplete = outageFeed is OutageFeedState.Loaded && networkAlertFeed is NetworkAlertFeedState.Loaded
    val publicFetchedAt = listOfNotNull((outageFeed as? OutageFeedState.Loaded)?.fetchedAt, (networkAlertFeed as? NetworkAlertFeedState.Loaded)?.fetchedAt).maxOrNull()
    val publicFetchedLabel = publicFetchedAt?.let { SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(it)) } ?: "—"

    fun loadEvents() {
        if (eventsLoadJob?.isActive == true) return
        val job = scope.launch(start = kotlinx.coroutines.CoroutineStart.LAZY) {
            eventsLoaded = false
            eventsError = null
            try {
                val latestEvents = withContext(Dispatchers.IO) {
                    NetworkEventStore(context).use { it.recent(40) }
                }
                events = latestEvents
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                eventsError = e.message ?: "خواندن تاریخچه رخدادها ناموفق بود."
            } finally {
                eventsLoaded = true
                if (eventsLoadJob === kotlinx.coroutines.currentCoroutineContext()[Job]) {
                    eventsLoadJob = null
                }
            }
        }
        eventsLoadJob = job
        job.start()
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                monitorEnabled = monitorPrefs.getBoolean(NetworkMonitoringService.KEY_ENABLED, false)
                alertsEnabled = monitorPrefs.getBoolean(NetworkMonitoringService.KEY_ALERTS_ENABLED, true)
                loadEvents()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    suspend fun refreshPublicFeeds() {
        if (loadingOutages) return
        loadingOutages = true
        try {
            val ioda = IodaOutageRepository()
            val (eventsResult, alertsResult) = coroutineScope {
                val eventsRequest = async { ioda.fetchRecent(7) }
                val alertsRequest = async { ioda.fetchNetworkAlerts(7) }
                eventsRequest.await() to alertsRequest.await()
            }
            outageFeed = eventsResult
            networkAlertFeed = alertsResult
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            val reason = e.message ?: "ارتباط با منبع عمومی ناموفق بود."
            outageFeed = OutageFeedState.Failed(reason)
            networkAlertFeed = NetworkAlertFeedState.Failed(reason)
        } finally {
            loadingOutages = false
        }
    }
    LaunchedEffect(Unit) {
        if (monitorEnabled) {
            // POST_NOTIFICATIONS is not a prerequisite for starting a foreground service.
            ContextCompat.startForegroundService(context, Intent(context, NetworkMonitoringService::class.java))
        }
    }
    LaunchedEffect(Unit) {
        while (isActive) {
            loadEvents()
            delay(30_000L)
        }
    }
    LaunchedEffect(Unit) {
        refreshPublicFeeds()
        while (isActive) {
            delay(15 * 60_000L)
            refreshPublicFeeds()
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(horizontal = 20.dp).padding(top = 20.dp)) {
        Text("NETWORK OPERATIONS", color = Cyan, fontSize = 10.sp, letterSpacing = 2.sp)
        Text("مرکز وضعیت شبکه", color = TextPrimary, fontSize = 23.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(16.dp))
        Surface(color = Panel, shape = RoundedCornerShape(22.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Radar, null, tint = Cyan, modifier = Modifier.size(25.dp))
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text("وضعیت اتصال این دستگاه", color = TextPrimary, fontWeight = FontWeight.SemiBold)
                        Text(if (network.validated) "اینترنت توسط اندروید تأیید شده" else if (network.connected) "شبکه متصل؛ اینترنت تأیید نشده" else "دستگاه آفلاین است", color = Muted, fontSize = 11.sp)
                    }
                    val statusColor = if (network.validated) Good else Warning
                    Surface(color = statusColor.copy(alpha = .14f), shape = RoundedCornerShape(30.dp)) {
                        Text(if (network.validated) "فعال" else "نامشخص", color = statusColor, fontSize = 10.sp, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                    }
                }
                Spacer(Modifier.height(15.dp))
                HorizontalDivider(color = Color(0xFF29394E))
                Spacer(Modifier.height(13.dp))
                Text("آزمایش دسترسی به چند مقصد مستقل", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Text("این بررسی فقط مسیر اینترنت همین گوشی را می‌سنجد؛ گزارش قطعی سراسری یا وضعیت اپراتورها نیست. برای سنجش، درخواست HTTPS به Cloudflare، Google و Quad9 ارسال می‌شود و IP عمومی دستگاه برای این سرویس‌ها قابل مشاهده است.", color = Muted, fontSize = 10.sp, lineHeight = 16.sp)
                Spacer(Modifier.height(12.dp))
                Button(onClick = {
                    checking = true; error = null
                    scope.launch {
                        try {
                            probes = NetworkDiagnostics().run()
                            checkedAt = System.currentTimeMillis()
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (e: Exception) {
                            error = e.message ?: "خطا در بررسی شبکه"
                        } finally {
                            checking = false
                        }
                    }
                }, enabled = !checking, modifier = Modifier.fillMaxWidth().height(46.dp), shape = RoundedCornerShape(14.dp), colors = ButtonDefaults.buttonColors(containerColor = Cyan, contentColor = Ink)) {
                    if (checking) CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Ink, strokeWidth = 2.dp)
                    else Icon(Icons.Rounded.NetworkCheck, null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (checking) "در حال بررسی مقصدها…" else "اجرای بررسی شبکه", fontWeight = FontWeight.Bold)
                }
                if (error != null) Text(error!!, color = Danger, fontSize = 11.sp)
                checkedAt?.let {
                    Text("آخرین بررسی: " + SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(it)), color = Muted, fontSize = 9.sp, modifier = Modifier.padding(top = 8.dp))
                }
            }
        }
        Surface(color = Panel, shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(15.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(color = Color(0xFF173344), shape = RoundedCornerShape(13.dp), modifier = Modifier.size(42.dp)) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Radar, null, tint = Cyan, modifier = Modifier.size(23.dp))
                        }
                    }
                    Spacer(Modifier.width(11.dp))
                    Column(Modifier.weight(1f)) {
                        Text("پایش زنده در پس‌زمینه", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        Text(if (monitorEnabled) "هر ۲ دقیقه سه مقصد بررسی می‌شوند؛ IP عمومی برای آن سرویس‌ها قابل مشاهده است" else "ثبت قطعی‌ها و بررسی دوره‌ای کیفیت در پس‌زمینه", color = Muted, fontSize = 9.sp)
                        if (monitorMessage != null) Text(monitorMessage!!, color = Warning, fontSize = 9.sp)
                    }
                    Switch(
                        checked = monitorEnabled,
                        onCheckedChange = { enabled ->
                            if (enabled) activateMonitor()
                            else {
                                context.stopService(Intent(context, NetworkMonitoringService::class.java))
                                monitorPrefs.edit().putBoolean(NetworkMonitoringService.KEY_ENABLED, false).apply()
                                monitorEnabled = false
                                monitorMessage = null
                            }
                        }
                    )
                }
                HorizontalDivider(color = Color(0xFF29394E), modifier = Modifier.padding(vertical = 10.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("اعلان رخدادهای شبکه", color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        Text(if (alertsEnabled) "اعلان قطع اتصال، بازگشت اینترنت و افت کیفیت فعال است" else "فقط اعلان دائمی پایش نمایش داده می‌شود", color = Muted, fontSize = 9.sp)
                    }
                    Switch(
                        checked = alertsEnabled,
                        enabled = monitorEnabled,
                        onCheckedChange = { enabled ->
                            alertsEnabled = enabled
                            monitorPrefs.edit().putBoolean(NetworkMonitoringService.KEY_ALERTS_ENABLED, enabled).apply()
                        }
                    )
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        if (probes.isNotEmpty()) {
            Spacer(Modifier.height(14.dp))
            Text("نتیجه مقصدها", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Spacer(Modifier.height(8.dp))
            probes.forEach { ProbeCard(it) }
        }
        if (probes.isNotEmpty()) {
            val reachable = probes.count { it.state != ProbeState.UNREACHABLE }
            val failed = probes.size - reachable
            val slow = probes.any { it.state == ProbeState.SLOW }
            val serviceErrors = probes.count { it.state == ProbeState.SERVICE_ERROR }
            val (diagnosisTitle, diagnosisText, diagnosisColor, confidence) = when {
                !network.connected -> Quadruple("اتصال شبکه برقرار نیست", "گوشی در حال حاضر شبکه فعالی گزارش نمی‌کند.", Danger, "اطمینان بالا")
                reachable == probes.size && network.validated && serviceErrors == 0 -> Quadruple("مقصدهای آزمایشی در دسترس‌اند", "در زمان بررسی، هر سه مقصد پاسخ داده‌اند؛ این نتیجه سلامت همه سرویس‌ها را تضمین نمی‌کند.", Good, "اطمینان متوسط")
                reachable == probes.size && network.validated && serviceErrors > 0 -> Quadruple("شبکه در دسترس است؛ بعضی سرورها خطا می‌دهند", "اتصال برقرار است، اما یک یا چند مقصد پاسخ HTTP خطای سرور داده‌اند. این مورد لزوماً اختلال اینترنت دستگاه نیست.", Warning, "اطمینان متوسط")
                reachable == probes.size && !network.validated -> Quadruple("مقصدها پاسخ می‌دهند، اما اینترنت تأیید نشده", "سرویس‌های منتخب در دسترس‌اند، ولی اندروید اتصال اینترنت را تأیید نکرده؛ احتمال صفحه ورود شبکه یا محدودیت اعتبارسنجی وجود دارد.", Warning, "اطمینان متوسط")
                reachable == 0 -> Quadruple("احتمال اختلال گسترده در مسیر این دستگاه", "هیچ‌یک از مقصدهای آزمایشی پاسخ نداده‌اند؛ این موضوع به‌تنهایی قطع سراسری اینترنت را اثبات نمی‌کند.", Danger, "اطمینان متوسط")
                else -> Quadruple("دسترسی به اینترنت ناپایدار یا گزینشی است", "بعضی مقصدها پاسخ داده‌اند و بعضی ناموفق بوده‌اند؛ مشکل می‌تواند مقصد-محور یا مسیر-محور باشد.", Warning, "اطمینان متوسط")
            }
            Surface(color = Panel, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Insights, null, tint = Cyan, modifier = Modifier.size(19.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("تحلیل مبتنی بر شواهد", color = Cyan, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.weight(1f))
                        Text(confidence, color = Muted, fontSize = 9.sp)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(diagnosisTitle, color = diagnosisColor, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(4.dp))
                    Text(diagnosisText, color = Muted, fontSize = 10.sp, lineHeight = 16.sp)
                    Spacer(Modifier.height(8.dp))
                    Text("$reachable مقصد از ${probes.size} مقصد پاسخ داده‌اند • $failed ناموفق${if (slow) " • پاسخ کند" else ""}${if (serviceErrors > 0) " • $serviceErrors خطای سرور" else ""}", color = TextPrimary, fontSize = 9.sp)
                    Spacer(Modifier.height(6.dp))
                    val publicEvidence = when {
                        operatorAlertCount > 0 && publicEventCount > 0 -> "سیگنال عمومی IODA: $publicEventCount رخداد کشوری و $operatorAlertCount هشدار ASN در بازه اخیر."
                        operatorAlertCount > 0 -> "سیگنال عمومی IODA: $operatorAlertCount هشدار شبکه‌ای در سطح ASN."
                        publicEventCount > 0 -> "سیگنال عمومی IODA: $publicEventCount رخداد اختلال کشوری در بازه اخیر."
                        publicDataComplete -> "در داده‌های IODA رویداد یا هشدار ثبت نشده؛ نبود گزارش، سلامت قطعی شبکه را ثابت نمی‌کند."
                        else -> "داده عمومی IODA کامل دریافت نشده و در این تحلیل لحاظ نشده است."
                    }
                    Text(publicEvidence, color = if (totalPublicSignals > 0) Warning else Muted, fontSize = 9.sp, lineHeight = 14.sp)
                }
            }
        }
        Spacer(Modifier.height(18.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("گزارش اختلالات عمومی • ایران", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text("منبع مستقل: IODA / Georgia Tech", color = Muted, fontSize = 9.sp)
                Text("آخرین دریافت موفق: $publicFetchedLabel", color = Muted, fontSize = 9.sp)
            }
            TextButton(onClick = {
                scope.launch { refreshPublicFeeds() }
            }, enabled = !loadingOutages) {
                if (loadingOutages) CircularProgressIndicator(modifier = Modifier.size(14.dp), color = Cyan, strokeWidth = 2.dp)
                else Icon(Icons.Rounded.Refresh, null, tint = Cyan)
                Text(if (loadingOutages) "در حال دریافت…" else "بروزرسانی", color = Cyan, fontSize = 10.sp)
            }
        }
        when (val feed = outageFeed) {
            null -> Text(if (loadingOutages) "در حال دریافت داده‌های عمومی…" else "اطلاعات هنوز دریافت نشده است.", color = Muted, fontSize = 11.sp)
            is OutageFeedState.Failed -> Surface(color = Panel, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(13.dp)) {
                    Text("وضعیت منبع نامشخص است", color = Warning, fontWeight = FontWeight.SemiBold, fontSize = 11.sp)
                    Text(feed.message, color = Muted, fontSize = 10.sp)
                }
            }
            is OutageFeedState.Loaded -> {
                if (feed.events.isEmpty()) {
                    Surface(color = Panel, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                        Text("در بازه ۷ روز اخیر رویدادی در خروجی این منبع برای ایران ثبت نشده است. نبود رویداد به معنی تضمین سلامت اینترنت نیست.", color = Muted, fontSize = 10.sp, lineHeight = 16.sp, modifier = Modifier.padding(13.dp))
                    }
                } else {
                    feed.events.take(12).forEach { PublicOutageCard(it) }
                    Text("دریافت: " + SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(feed.fetchedAt)), color = Muted, fontSize = 9.sp)
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        RegionalOutageMap(showSignal = totalPublicSignals > 0, eventCount = totalPublicSignals, dataComplete = publicDataComplete)
        Spacer(Modifier.height(14.dp))
        Text("هشدار شبکه‌های اپراتوری (ASN)", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        Text("مقایسه سیگنال‌های شبکه با خط مبنای IODA", color = Muted, fontSize = 9.sp)
        Spacer(Modifier.height(8.dp))
        when (val feed = networkAlertFeed) {
            null -> Text("در حال دریافت هشدارهای شبکه…", color = Muted, fontSize = 10.sp)
            is NetworkAlertFeedState.Failed -> Surface(color = Panel, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Text("وضعیت شبکه‌های اپراتوری نامشخص است", color = Warning, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    Text(feed.message, color = Muted, fontSize = 9.sp)
                }
            }
            is NetworkAlertFeedState.Loaded -> {
                val significant = feed.alerts.filter { it.level == "warning" || it.level == "critical" }.take(12)
                if (significant.isEmpty()) {
                    Surface(color = Panel, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                        Text("در داده‌های دریافتی IODA هشدار با سطح شناخته‌شده warning یا critical برای ASNهای مرتبط با ایران دیده نشد. نبود هشدار، سلامت همه اپراتورها را ثابت نمی‌کند.", color = Muted, fontSize = 10.sp, lineHeight = 16.sp, modifier = Modifier.padding(12.dp))
                    }
                } else {
                    significant.forEach { NetworkAlertCard(it) }
                }
            }
        }
        Spacer(Modifier.height(18.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("رخدادهای ثبت‌شده", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp, modifier = Modifier.weight(1f))
            TextButton(onClick = { loadEvents() }) { Icon(Icons.Rounded.Refresh, null, tint = Cyan); Text("بروزرسانی", color = Cyan, fontSize = 10.sp) }
        }
        if (events.isEmpty()) {
            Text(eventsError ?: if (eventsLoaded) "هنوز رخداد تغییری ثبت نشده است." else "در حال بارگذاری رخدادها…", color = if (eventsError != null) Warning else Muted, fontSize = 11.sp)
        } else {
            events.forEach { EventCard(it) }
        }
    }
}

@Composable
private fun NetworkAlertCard(alert: PublicNetworkAlert) {
    val asnLabel = alert.asn.uppercase().removePrefix("AS")
    val alertTime = remember(alert.occurredAt) {
        if (alert.occurredAt > 0L) SimpleDateFormat("MM/dd  HH:mm", Locale.getDefault()).format(Date(alert.occurredAt * 1000L)) else "زمان نامشخص"
    }
    val color = when (alert.level) {
        "critical" -> Danger
        "warning" -> Warning
        "normal" -> Good
        else -> Muted
    }
    val levelLabel = when (alert.level) {
        "critical" -> "بحرانی"
        "warning" -> "هشدار"
        "normal" -> "عادی"
        else -> "نامشخص"
    }
    val sourceLabel = when (alert.source.lowercase()) {
        "bgp" -> "مسیرهای BGP"
        "ping-slash24" -> "پایش دسترسی"
        "merit-nt" -> "تلسکوپ شبکه"
        else -> alert.source
    }
    val drop = if (alert.baselineValue > 0.0 && alert.currentValue < alert.baselineValue) {
        ((alert.baselineValue - alert.currentValue) / alert.baselineValue * 100).toInt()
    } else null
    Surface(color = Panel, shape = RoundedCornerShape(15.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 7.dp)) {
        Column(Modifier.padding(13.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(alert.organization, color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    Text("AS$asnLabel • $sourceLabel", color = Muted, fontSize = 9.sp)
                }
                Surface(color = color.copy(alpha = 0.14f), shape = RoundedCornerShape(30.dp)) {
                    Text(levelLabel, color = color, fontSize = 9.sp, modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp))
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("مقدار فعلی: ${alert.currentValue.toInt()}", color = Muted, fontSize = 9.sp)
                Text("خط مبنا: ${alert.baselineValue.toInt()}", color = Muted, fontSize = 9.sp)
                Text(drop?.let { "افت $it٪" } ?: "افت نامشخص", color = if (drop != null && drop >= 20) Warning else Muted, fontSize = 9.sp)
            }
            Spacer(Modifier.height(5.dp))
            Text("زمان سیگنال: $alertTime", color = Muted, fontSize = 8.sp)
            if (alert.condition.isNotBlank()) Text("شرط تشخیص: ${alert.condition}", color = Muted, fontSize = 8.sp, maxLines = 2)
        }
    }
}

@Composable
private fun PublicOutageCard(event: PublicOutageEvent) {
    val sourceName = when (event.source.lowercase()) {
        "bgp" -> "مسیرهای BGP"
        "ping-slash24" -> "پایش فعال شبکه"
        "merit-nt" -> "تلسکوپ شبکه"
        else -> event.source
    }
    val startText = remember(event.startedAt) {
        if (event.startedAt > 0L) SimpleDateFormat("MM/dd  HH:mm", Locale.getDefault()).format(Date(event.startedAt * 1000L)) else "زمان نامشخص"
    }
    val durationText = remember(event.durationSeconds) {
        if (event.durationSeconds <= 0L) "مدت نامشخص" else {
            val hours = event.durationSeconds / 3600
            val minutes = (event.durationSeconds % 3600) / 60
            if (hours > 0) "${hours}ساعت و ${minutes}دقیقه" else "${minutes}دقیقه"
        }
    }
    val statusText = when (event.isOngoing) {
        true -> "در جریان"
        false -> "پایان‌یافته"
        null -> "وضعیت نامشخص"
    }
    val statusColor = if (event.isOngoing == true) Warning else Muted
    Surface(color = Panel, shape = RoundedCornerShape(15.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 7.dp)) {
        Row(Modifier.padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Public, null, tint = Warning, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(sourceName, color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                Text("شروع: $startText • مدت: $durationText", color = Muted, fontSize = 9.sp)
            }
            Surface(color = statusColor.copy(alpha = 0.13f), shape = RoundedCornerShape(50)) {
                Text(statusText, color = statusColor, fontSize = 8.sp, modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp))
            }
        }
    }
}

@Composable
private fun ProbeCard(probe: ProbeResult) {
    val color = when (probe.state) { ProbeState.REACHABLE -> Good; ProbeState.SLOW, ProbeState.SERVICE_ERROR -> Warning; ProbeState.UNREACHABLE -> Danger }
    val label = when (probe.state) { ProbeState.REACHABLE -> "در دسترس"; ProbeState.SLOW -> "کند"; ProbeState.SERVICE_ERROR -> "خطای سرویس"; ProbeState.UNREACHABLE -> "ناموفق" }
    Surface(color = Panel, shape = RoundedCornerShape(15.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 7.dp)) {
        Row(Modifier.padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).background(color, RoundedCornerShape(50)))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(probe.name, color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Text(probe.detail, color = Muted, fontSize = 9.sp, maxLines = 1)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(label, color = color, fontSize = 10.sp)
                Text(probe.latencyMs?.let { "${it} ms" } ?: "—", color = Muted, fontSize = 10.sp)
            }
        }
    }
}

@Composable
private fun EventCard(event: NetworkEvent) {
    val icon = when (event.type) {
        NetworkEventType.CONNECTED, NetworkEventType.INTERNET_RESTORED -> Icons.Rounded.Wifi
        NetworkEventType.DISCONNECTED, NetworkEventType.INTERNET_LOST -> Icons.Rounded.WifiOff
        NetworkEventType.NETWORK_CHANGED -> Icons.Rounded.SwapHoriz
        NetworkEventType.QUALITY_DEGRADED -> Icons.Rounded.TrendingDown
        NetworkEventType.QUALITY_RECOVERED -> Icons.Rounded.TrendingUp
    }
    val color = when (event.type) {
        NetworkEventType.CONNECTED, NetworkEventType.INTERNET_RESTORED -> Good
        NetworkEventType.DISCONNECTED, NetworkEventType.INTERNET_LOST -> Danger
        NetworkEventType.NETWORK_CHANGED, NetworkEventType.QUALITY_DEGRADED -> Warning
        NetworkEventType.QUALITY_RECOVERED -> Good
    }
    val time = remember(event.occurredAt) { SimpleDateFormat("MM/dd  HH:mm:ss", Locale.getDefault()).format(Date(event.occurredAt)) }
    Surface(color = Panel, shape = RoundedCornerShape(15.dp), modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = color, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(event.detail, color = TextPrimary, fontSize = 11.sp)
                Text("${event.networkLabel}  •  $time", color = Muted, fontSize = 9.sp)
            }
        }
    }
}
