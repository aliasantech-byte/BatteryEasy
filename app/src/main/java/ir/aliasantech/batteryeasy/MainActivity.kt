package ir.aliasantech.batteryeasy

import android.Manifest
import android.content.BroadcastReceiver
import android.content.pm.PackageManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import java.util.concurrent.TimeUnit

private val Background = Color(0xFF071426)
private val Navy = Color(0xFF10243F)
private val CardTop = Color(0xFF203B5E)
private val Green = Color(0xFF35E49A)
private val Cyan = Color(0xFF48C9F5)
private val Muted = Color(0xFFAFC3D9)
private val White = Color(0xFFF5FAFF)
private val Orange = Color(0xFFFFB45C)
private val Red = Color(0xFFFF727A)

data class BatteryInfo(
    val level: Int = -1,
    val temperatureC: Float? = null,
    val voltageV: Float? = null,
    val status: String = "نامشخص",
    val plugged: String = "متصل نیست"
)

class MainActivity : ComponentActivity() {
    private var batteryInfo by mutableStateOf(BatteryInfo())

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            intent ?: return
            val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
            val tempRaw = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1)
            val voltageRaw = intent.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1)
            val statusRaw = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
            val pluggedRaw = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)

            batteryInfo = BatteryInfo(
                level = if (level >= 0) level * 100 / scale else -1,
                temperatureC = if (tempRaw >= 0) tempRaw / 10f else null,
                voltageV = if (voltageRaw > 0) voltageRaw / 1000f else null,
                status = when (statusRaw) {
                    BatteryManager.BATTERY_STATUS_CHARGING -> "در حال شارژ"
                    BatteryManager.BATTERY_STATUS_DISCHARGING -> "در حال مصرف"
                    BatteryManager.BATTERY_STATUS_FULL -> "شارژ کامل"
                    BatteryManager.BATTERY_STATUS_NOT_CHARGING -> "شارژ نمی‌شود"
                    else -> "نامشخص"
                },
                plugged = when (pluggedRaw) {
                    BatteryManager.BATTERY_PLUGGED_AC -> "شارژر برق"
                    BatteryManager.BATTERY_PLUGGED_USB -> "USB"
                    BatteryManager.BATTERY_PLUGGED_WIRELESS -> "بی‌سیم"
                    else -> "متصل نیست"
                }
            )
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val batteryFilter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        registerReceiver(batteryReceiver, batteryFilter)
        // Read the sticky battery snapshot immediately; do not wait for the next battery event.
        registerReceiver(null, batteryFilter)?.let { batteryReceiver.onReceive(this, it) }

        val alertWork = PeriodicWorkRequestBuilder<BatteryAlertWorker>(15, TimeUnit.MINUTES).build()
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            "battery_easy_periodic_alerts",
            ExistingPeriodicWorkPolicy.UPDATE,
            alertWork
        )

        setContent { MaterialTheme { BatteryEasyHome(batteryInfo) } }

        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 2001)
        }
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(batteryReceiver) }
        super.onDestroy()
    }
}

@Composable
private fun BatteryEasyHome(info: BatteryInfo) {
    var doctorExpanded by remember { mutableStateOf(false) }
    val temperature = info.temperatureC
    val isHot = temperature != null && temperature >= 45f
    val isWarm = temperature != null && temperature >= 40f
    val accent = if (isHot) Red else if (isWarm) Orange else Green

    val doctorTitle = when {
        temperature == null -> "اطلاعات دما در دسترس نیست"
        isHot -> "دمای باتری بالاتر از حد معمول است"
        isWarm -> "باتری کمی گرم شده است"
        info.level in 0..15 -> "شارژ باتری رو به کاهش است"
        else -> "وضعیت فعلی عادی به نظر می‌رسد"
    }
    val doctorAdvice = when {
        temperature == null -> "گوشی امکان گزارش دمای باتری را در اختیار برنامه نگذاشته است. بعداً دوباره بررسی کن."
        isHot -> "اگر گوشی در حال شارژ است، شارژ را متوقف کن. استفاده سنگین را کنار بگذار و دستگاه را در محیطی خنک و دور از تابش مستقیم قرار بده تا به‌تدریج خنک شود."
        isWarm -> "برای کاهش گرما، هنگام شارژ بازی یا برنامه‌های سنگین اجرا نکن و گوشی را از محیط گرم دور نگه دار."
        info.level in 0..15 -> "در فرصت مناسب از شارژر و کابل سالم و سازگار با گوشی استفاده کن. لازم نیست باتری را عمداً کاملاً خالی کنی."
        else -> "فعلاً اقدام خاصی لازم نیست. از گرمای زیاد دوری کن و از شارژر استاندارد و سالم استفاده کن."
    }

    Surface(modifier = Modifier.fillMaxSize(), color = Background) {
        Box(modifier = Modifier.fillMaxSize()) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0xFF153D59).copy(alpha = 0.45f), Color.Transparent),
                        center = Offset(size.width * 0.9f, size.height * 0.08f),
                        radius = size.width * 0.7f
                    ),
                    radius = size.width * 0.7f,
                    center = Offset(size.width * 0.9f, size.height * 0.08f)
                )
                drawCircle(
                    color = Cyan.copy(alpha = 0.06f),
                    radius = size.width * 0.38f,
                    center = Offset(size.width * 0.02f, size.height * 0.56f)
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp, vertical = 22.dp),
                verticalArrangement = Arrangement.spacedBy(17.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("BATTERY EASY", color = Cyan, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 2.sp)
                        Text("باتری آسان هوشمند", color = White, fontSize = 23.sp, fontWeight = FontWeight.ExtraBold)
                        Text("مراقبت هوشمند، ساده و آفلاین", color = Muted, fontSize = 12.sp)
                    }
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .shadow(12.dp, CircleShape)
                            .background(Brush.linearGradient(listOf(Color(0xFF2CDE9A), Color(0xFF1687B8))), CircleShape)
                            .border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("⚡", fontSize = 27.sp)
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .shadow(18.dp, RoundedCornerShape(30.dp))
                        .background(
                            Brush.linearGradient(listOf(Color(0xFF1E4567), Color(0xFF122943), Color(0xFF102039))),
                            RoundedCornerShape(30.dp)
                        )
                        .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(30.dp))
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("نمای کلی باتری", color = White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Text("● زنده", color = Green, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.height(12.dp))
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(184.dp)) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val stroke = 13.dp.toPx()
                            drawArc(
                                color = Color.White.copy(alpha = 0.09f),
                                startAngle = -90f,
                                sweepAngle = 360f,
                                useCenter = false,
                                style = Stroke(width = stroke, cap = StrokeCap.Round)
                            )
                            if (info.level >= 0) {
                                drawArc(
                                    brush = Brush.sweepGradient(listOf(Green, Cyan, Green)),
                                    startAngle = -90f,
                                    sweepAngle = 360f * info.level.coerceIn(0, 100) / 100f,
                                    useCenter = false,
                                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                                )
                            }
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(if (info.level >= 0) "${info.level}٪" else "--", color = White, fontSize = 43.sp, fontWeight = FontWeight.Black)
                            Text("میزان شارژ", color = Muted, fontSize = 12.sp)
                            Spacer(Modifier.height(5.dp))
                            Text(info.status, color = Green, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("منبع برق: ${info.plugged}", color = Muted, fontSize = 12.sp)
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("وضعیت لحظه‌ای", color = White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.weight(1f))
                    Text("اطلاعات دستگاه", color = Muted, fontSize = 11.sp)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    MetricCard("🌡", "دمای باتری", temperature?.let { String.format(Locale("fa", "IR"), "%.1f °C", it) } ?: "--", "درجه سانتی‌گراد", Modifier.weight(1f), accent)
                    MetricCard("⚡", "ولتاژ", info.voltageV?.let { String.format(Locale("fa", "IR"), "%.2f V", it) } ?: "--", "ولت", Modifier.weight(1f), Cyan)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    MetricCard("🔌", "وضعیت شارژ", info.status, "گزارش سیستم", Modifier.weight(1f), Green)
                    MetricCard("🔋", "منبع تغذیه", info.plugged, "اتصال فعلی", Modifier.weight(1f), Cyan)
                }

                AlertCenterCard(info)

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Brush.linearGradient(listOf(Color(0xFF243E60), Color(0xFF142A45))), RoundedCornerShape(22.dp))
                        .border(1.dp, Cyan.copy(alpha = 0.22f), RoundedCornerShape(22.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Text("راهنمای هوشمند خرید شارژر", color = White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Text("مدل شناسایی‌شده: ${Build.MANUFACTURER} ${Build.MODEL}", color = Cyan, fontSize = 12.sp)
                    Text(
                        "ولتاژی که در آمار باتری می‌بینی، ولتاژ خود باتری است؛ نه ولتاژ خروجی شارژر. برای خرید، شارژر استاندارد و سازگار با مدل دقیق گوشی و فناوری شارژ آن انتخاب کن.",
                        color = Muted, fontSize = 11.sp, lineHeight = 18.sp
                    )
                    Text(
                        "فعلاً توان و ولتاژ شارژر پیشنهادی را حدس نمی‌زنیم؛ اطلاعات دقیق پشتیبانی شارژ این مدل باید از مشخصات رسمی سازنده تأیید شود.",
                        color = Orange, fontSize = 11.sp, lineHeight = 18.sp
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .shadow(16.dp, RoundedCornerShape(26.dp))
                        .background(
                            Brush.linearGradient(listOf(Color(0xFF174E54), Color(0xFF17344D), Color(0xFF172944))),
                            RoundedCornerShape(26.dp)
                        )
                        .border(1.dp, Green.copy(alpha = 0.35f), RoundedCornerShape(26.dp))
                        .padding(18.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier.size(46.dp).background(Green.copy(alpha = 0.15f), RoundedCornerShape(15.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("🩺", fontSize = 25.sp)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("دکتر هوشمند باتری", color = White, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
                            Text("تحلیل آفلاین اطلاعات فعلی", color = Green, fontSize = 11.sp)
                        }
                        Text(if (isHot) "!" else "✦", color = accent, fontSize = 24.sp, fontWeight = FontWeight.Black)
                    }
                    Spacer(Modifier.height(14.dp))
                    Text(doctorTitle, color = White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        if (doctorExpanded) doctorAdvice else "برای دریافت راهنمای متناسب با دما و میزان شارژ فعلی، بررسی هوشمند را اجرا کن.",
                        color = Muted,
                        fontSize = 12.sp,
                        lineHeight = 19.sp
                    )
                    Spacer(Modifier.height(14.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(15.dp))
                            .background(Brush.horizontalGradient(listOf(Color(0xFF2DDB9A), Color(0xFF1BA6B5))))
                            .clickable { doctorExpanded = !doctorExpanded }
                            .padding(vertical = 13.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            if (doctorExpanded) "بستن نتیجه بررسی  ↑" else "✦  بررسی هوشمند باتری",
                            color = Color(0xFF062337),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "این راهنما بر اساس داده‌های قابل‌دسترسی سیستم است و تشخیص قطعی سلامت یا ظرفیت باتری نیست.",
                        color = Muted.copy(alpha = 0.8f),
                        fontSize = 10.sp,
                        lineHeight = 15.sp
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 10.dp),
                    horizontalArrangement = Arrangement.Center
                ) {
                    Text("نسخه ۱.۳ آزمایشی  •  ساخته‌شده با علی آسان", color = Muted, fontSize = 10.sp)
                }
            }
        }
    }
}


@Composable
private fun AlertCenterCard(info: BatteryInfo) {
    val temp = info.temperatureC
    val isHot = temp != null && temp >= 45f
    val isWarm = temp != null && temp >= 40f
    val low = info.level in 0..20 && info.plugged == "متصل نیست"
    val high = info.level >= 80 && info.plugged != "متصل نیست"
    val headline = when {
        isHot -> "دمای باتری بالاست"
        isWarm -> "باتری گرم شده است"
        low -> "زمان بررسی اتصال شارژر"
        high -> "شارژ به محدوده پیشنهادی رسیده"
        else -> "هشدار فعالی شناسایی نشد"
    }
    val advice = when {
        isHot -> "اگر گوشی در حال شارژ است، شارژ را متوقف کن و اجازه بده دستگاه در محیط خنک و ایمن به‌تدریج خنک شود."
        isWarm -> "هنگام شارژ از بازی و برنامه‌های سنگین دوری کن و گوشی را از محیط گرم دور نگه دار."
        low -> "شارژ باتری ۲۰٪ یا کمتر است؛ در صورت نیاز آن را به شارژر استاندارد و سازگار متصل کن."
        high -> "شارژ باتری به ۸۰٪ یا بیشتر رسیده؛ اگر به شارژ کامل نیاز نداری، می‌توانی شارژر را جدا کنی."
        else -> "مربی در پس‌زمینه وضعیت شارژ و دمای باتری را به‌صورت دوره‌ای بررسی می‌کند."
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Brush.linearGradient(listOf(Color(0xFF263B59), Color(0xFF14263F))), RoundedCornerShape(22.dp))
            .border(1.dp, (if (isHot) Red else if (isWarm) Orange else Cyan).copy(alpha = 0.35f), RoundedCornerShape(22.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("🔔", fontSize = 20.sp)
            Spacer(Modifier.width(8.dp))
            Text("مرکز هشدار هوشمند", color = White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
        Text(headline, color = if (isHot) Red else if (isWarm) Orange else Green, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        Text(advice, color = Muted, fontSize = 12.sp, lineHeight = 19.sp)
        Text(
            "یادآوری‌ها در پس‌زمینه تقریباً هر ۱۵ دقیقه بررسی می‌شوند؛ ممکن است به‌دلیل مدیریت باتری اندروید با تأخیر برسند. دمای پردازنده یا بدنه در همه گوشی‌ها برای برنامه قابل‌دسترسی نیست؛ فعلاً دمای باتری نمایش داده می‌شود.",
            color = Muted.copy(alpha = 0.8f), fontSize = 10.sp, lineHeight = 16.sp
        )
        Text(
            "اعلان‌ها به اجازه شما نیاز دارند. این برنامه شارژ را به‌صورت خودکار قطع نمی‌کند.",
            color = Orange, fontSize = 10.sp, lineHeight = 15.sp
        )
    }
}

@Composable
private fun MetricCard(
    icon: String,
    title: String,
    value: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    accent: Color
) {
    Column(
        modifier = modifier
            .heightIn(min = 116.dp)
            .shadow(10.dp, RoundedCornerShape(22.dp))
            .background(Brush.linearGradient(listOf(CardTop, Navy)), RoundedCornerShape(22.dp))
            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(22.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(icon, fontSize = 18.sp)
            Spacer(Modifier.width(7.dp))
            Text(title, color = Muted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        }
        Text(value, color = accent, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
        Text(subtitle, color = Muted.copy(alpha = 0.75f), fontSize = 9.sp)
    }
}
