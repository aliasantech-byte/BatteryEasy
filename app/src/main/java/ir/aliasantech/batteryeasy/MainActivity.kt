package ir.aliasantech.batteryeasy

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Navy = Color(0xFF101D35)
private val Card = Color(0xFF1B2B48)
private val Green = Color(0xFF25C878)
private val Muted = Color(0xFFB5C5D8)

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
        registerReceiver(batteryReceiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        setContent { MaterialTheme { BatteryEasyHome(batteryInfo) } }
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(batteryReceiver) }
        super.onDestroy()
    }
}

@Composable
private fun BatteryEasyHome(info: BatteryInfo) {
    Surface(modifier = Modifier.fillMaxSize(), color = Navy) {
        Column(
            modifier = Modifier.fillMaxSize().padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("باتری آسان هوشمند", color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Bold)
                    Text("دستیار آفلاین مراقبت از باتری", color = Muted, fontSize = 13.sp)
                }
                Text("⚡", color = Green, fontSize = 30.sp)
            }
            Column(
                modifier = Modifier.fillMaxWidth().background(Card, RoundedCornerShape(24.dp)).padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("درصد شارژ فعلی", color = Muted, fontSize = 14.sp)
                Spacer(Modifier.height(6.dp))
                Text(if (info.level >= 0) "${info.level}٪" else "--", color = Green, fontSize = 46.sp, fontWeight = FontWeight.Bold)
                Text(info.status, color = Color.White, fontSize = 14.sp)
            }
            Text("اطلاعات باتری", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                InfoCard("دمای باتری", info.temperatureC?.let { "%.1f °C".format(it) } ?: "ناموجود", Modifier.weight(1f))
                InfoCard("ولتاژ", info.voltageV?.let { "%.2f V".format(it) } ?: "ناموجود", Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                InfoCard("وضعیت", info.status, Modifier.weight(1f))
                InfoCard("منبع برق", info.plugged, Modifier.weight(1f))
            }
            val advice = when {
                info.temperatureC == null -> "اطلاعات دما از دستگاه دریافت نشد."
                info.temperatureC >= 45f -> "دمای باتری بالاست؛ شارژ را متوقف کن و اجازه بده دستگاه در محیطی خنک و ایمن به دمای عادی برگردد."
                info.temperatureC >= 40f -> "دمای باتری کمی بالاست؛ هنگام شارژ از کار سنگین با گوشی خودداری کن."
                else -> "فعلاً دمای گزارش‌شده در محدوده معمول است. برای مراقبت بهتر، از گرمای زیاد دوری کن."
            }
            Column(modifier = Modifier.fillMaxWidth().background(Card, RoundedCornerShape(20.dp)).padding(18.dp)) {
                Text("راهنمای هوشمند", color = Green, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Spacer(Modifier.height(7.dp))
                Text(advice, color = Color.White, fontSize = 13.sp, lineHeight = 20.sp)
            }
            Spacer(Modifier.weight(1f))
            Text("نسخه آزمایشی ۱.۰ • کاملاً آفلاین", color = Muted, fontSize = 11.sp, modifier = Modifier.align(Alignment.CenterHorizontally))
            Text(
                "سلامت باتری در این نسخه اندازه‌گیری نمی‌شود؛ اطلاعات سلامت فقط در صورت پشتیبانی دستگاه و با روش معتبر اضافه خواهد شد.",
                color = Muted, fontSize = 10.sp, lineHeight = 15.sp
            )
        }
    }
}

@Composable
private fun InfoCard(title: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier.background(Card, RoundedCornerShape(18.dp)).padding(15.dp)) {
        Text(title, color = Muted, fontSize = 12.sp)
        Spacer(Modifier.height(7.dp))
        Text(value, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
    }
}
