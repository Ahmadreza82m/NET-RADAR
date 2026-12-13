package com.netradar.app.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.netradar.app.data.NetworkEventStore
import com.netradar.app.data.SpeedTestHistoryStore
import com.netradar.app.ui.theme.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SettingsScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pendingAction by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    val version = remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "1.0.0" }.getOrDefault("1.0.0")
    }
    var hasConsent by remember {
        mutableStateOf(context.getSharedPreferences("netradar_privacy", 0).getBoolean("mlab_ndt7_consent", false))
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(horizontal = 20.dp).padding(top = 22.dp, bottom = 24.dp)) {
        Text("PREFERENCES", color = Cyan, fontSize = 10.sp, letterSpacing = 2.sp)
        Text("تنظیمات", color = TextPrimary, fontSize = 23.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(20.dp))

        SettingsSection(title = "مدیریت داده‌ها", subtitle = "تاریخچه تست‌ها و رخدادهای دستگاه در حافظه محلی برنامه نگهداری می‌شوند.") {
            SettingsAction(Icons.Rounded.History, "پاک‌کردن تاریخچه تست‌ها", "نتایج سرعت ذخیره‌شده را حذف می‌کند.") {
                pendingAction = "tests"
            }
            HorizontalDivider(color = Color(0xFF29394E))
            SettingsAction(Icons.Rounded.DeleteSweep, "پاک‌کردن رخدادهای شبکه", "گزارش قطعی‌ها و تغییرات اتصال را حذف می‌کند.") {
                pendingAction = "events"
            }
        }

        Spacer(Modifier.height(14.dp))
        SettingsSection(title = "حریم خصوصی", subtitle = "تست M-Lab داده‌های فنی را عمومی می‌کند؛ درخواست‌های IODA و پایش پس‌زمینه نیز IP عمومی را برای سرویس مقصد قابل مشاهده می‌کنند.") {
            SettingsAction(
                Icons.Rounded.Public,
                "رضایت داده‌های M-Lab",
                if (hasConsent) "رضایت فعلی ثبت شده است؛ برای درخواست دوباره آن را لغو کن." else "برای تست NDT7 هنوز رضایتی ثبت نشده است."
            ) {
                if (hasConsent) pendingAction = "consent"
                else message = "هنوز رضایت M-Lab ثبت نشده است؛ اولین بار که تست سرعت را اجرا کنید، توضیحات کامل نمایش داده می‌شود."
            }
            HorizontalDivider(color = Color(0xFF29394E))
            SettingsAction(Icons.Rounded.Security, "سیاست حریم خصوصی M-Lab", "نحوه جمع‌آوری و انتشار داده‌های تست.") {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.measurementlab.net/privacy/")))
            }
        }

        Spacer(Modifier.height(14.dp))
        SettingsSection(title = "درباره برنامه", subtitle = "NETRADAR • Network Intelligence") {
            Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Radar, null, tint = Cyan, modifier = Modifier.size(24.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("NETRADAR", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Text("نسخه $version", color = Muted, fontSize = 10.sp)
                }
                Text("Android", color = Cyan, fontSize = 10.sp)
            }
        }

        if (message != null) {
            Spacer(Modifier.height(14.dp))
            Text(message!!, color = if (message!!.contains("ناموفق")) Danger else Good, fontSize = 11.sp)
        }
    }

    if (pendingAction != null) {
        val title = when (pendingAction) {
            "tests" -> "حذف تاریخچه تست‌ها؟"
            "events" -> "حذف رخدادهای شبکه؟"
            else -> "لغو رضایت M-Lab؟"
        }
        val body = when (pendingAction) {
            "tests" -> "تمام نتایج تست سرعت ذخیره‌شده روی این دستگاه حذف می‌شوند."
            "events" -> "تمام رخدادهای اتصال و کیفیت شبکه حذف می‌شوند."
            else -> "این کار فقط تست‌های آینده را متوقف می‌کند؛ داده‌های قبلی ارسال‌شده به دیتاست عمومی M-Lab با این گزینه حذف نمی‌شوند."
        }
        AlertDialog(
            onDismissRequest = { pendingAction = null },
            containerColor = Panel,
            title = { Text(title, color = TextPrimary, fontWeight = FontWeight.Bold) },
            text = { Text(body, color = Muted, fontSize = 12.sp) },
            confirmButton = {
                TextButton(onClick = {
                    val action = pendingAction
                    pendingAction = null
                    scope.launch {
                        try {
                            when (action) {
                                "tests" -> withContext(Dispatchers.IO) { SpeedTestHistoryStore(context).use { it.clear() } }
                                "events" -> withContext(Dispatchers.IO) { NetworkEventStore(context).use { it.clear() } }
                                "consent" -> {
                                    context.getSharedPreferences("netradar_privacy", 0).edit().remove("mlab_ndt7_consent").apply()
                                    hasConsent = false
                                }
                            }
                            message = when (action) {
                                "tests" -> "تاریخچه تست‌ها پاک شد."
                                "events" -> "رخدادهای شبکه پاک شدند."
                                else -> "رضایت M-Lab لغو شد."
                            }
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (e: Exception) {
                            message = "انجام عملیات ناموفق بود: ${e.message ?: "خطای حافظه"}"
                        }
                    }
                }) { Text("تأیید", color = Danger) }
            },
            dismissButton = {
                TextButton(onClick = { pendingAction = null }) { Text("انصراف", color = Muted) }
            }
        )
    }
}

@Composable
private fun SettingsSection(title: String, subtitle: String, content: @Composable ColumnScope.() -> Unit) {
    Surface(color = Panel, shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(15.dp)) {
            Text(title, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Text(subtitle, color = Muted, fontSize = 9.sp, lineHeight = 14.sp)
            Spacer(Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
private fun SettingsAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    TextButton(onClick = onClick, contentPadding = PaddingValues(vertical = 7.dp, horizontal = 0.dp), modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = Cyan, modifier = Modifier.size(21.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.Start) {
                Text(title, color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                Text(subtitle, color = Muted, fontSize = 9.sp, lineHeight = 13.sp)
            }
            Icon(Icons.Rounded.ChevronLeft, null, tint = Muted, modifier = Modifier.size(18.dp))
        }
    }
}
