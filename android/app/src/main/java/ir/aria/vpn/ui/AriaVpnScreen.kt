package ir.aria.vpn.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private data class DemoServer(val name: String, val region: String, val status: String)

private val demoServers = listOf(
    DemoServer("آلمان - فرانکفورت", "اروپا", "نمونه نمایشی"),
    DemoServer("هلند - آمستردام", "اروپا", "نمونه نمایشی"),
    DemoServer("فنلاند - هلسینکی", "اروپا", "نمونه نمایشی"),
    DemoServer("ترکیه - استانبول", "آسیا", "نمونه نمایشی")
)

@Composable
fun AriaVpnScreen() {
    var search by remember { mutableStateOf("") }
    var page by remember { mutableStateOf(0) }
    val pageSize = 3
    val filtered = demoServers.filter {
        it.name.contains(search, ignoreCase = true) || it.region.contains(search, ignoreCase = true)
    }
    val pageCount = ((filtered.size + pageSize - 1) / pageSize).coerceAtLeast(1)
    val safePage = page.coerceIn(0, pageCount - 1)
    val visible = filtered.drop(safePage * pageSize).take(pageSize)

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Row(
                modifier = Modifier.fillMaxSize().padding(horizontal = 42.dp, vertical = 28.dp),
                horizontalArrangement = Arrangement.spacedBy(28.dp)
            ) {
                Column(
                    modifier = Modifier.weight(1.2f).fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column {
                            Text("ARIA VPN", color = MaterialTheme.colorScheme.primary, fontSize = 30.sp, fontWeight = FontWeight.Black, letterSpacing = 3.sp)
                            Text("اتصال امن، ساده و هوشمند", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 16.sp)
                        }
                        Spacer(Modifier.weight(1f))
                        StatusPill()
                    }
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF142746)),
                        shape = RoundedCornerShape(24.dp)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(24.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text("وضعیت اتصال", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 18.sp)
                            Text("هنوز متصل نشده‌اید", fontSize = 27.sp, fontWeight = FontWeight.Bold)
                            Text(
                                "موتور اتصال هنوز پیاده‌سازی نشده است؛ این نسخه فقط رابط کاربری را نمایش می‌دهد.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 16.sp
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                MetricCard("دانلود", "—")
                                MetricCard("آپلود", "—")
                                MetricCard("پینگ", "—")
                            }
                        }
                    }
                    Button(
                        onClick = {},
                        enabled = false,
                        modifier = Modifier.height(54.dp),
                        colors = ButtonDefaults.buttonColors(disabledContainerColor = Color(0xFF31516A))
                    ) { Text("اتصال (در دست توسعه)", fontSize = 17.sp) }
                    Spacer(Modifier.weight(1f))
                    Text("نسخه آزمایشی ۰.۱.۰", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                }

                Column(
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text("انتخاب سرور", fontSize = 25.sp, fontWeight = FontWeight.Bold)
                    OutlinedTextField(
                        value = search,
                        onValueChange = { search = it; page = 0 },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("جست‌وجوی کشور یا شهر") }
                    )
                    if (visible.isEmpty()) {
                        Text("سروری با این عبارت پیدا نشد.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        visible.forEach { ServerCard(it) }
                    }
                    Spacer(Modifier.weight(1f))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(onClick = { if (safePage > 0) page = safePage - 1 }, enabled = safePage > 0) { Text("قبلی") }
                        Text("صفحه ${safePage + 1} از ${pageCount}", fontSize = 15.sp)
                        Button(onClick = { if (safePage < pageCount - 1) page = safePage + 1 }, enabled = safePage < pageCount - 1) { Text("بعدی") }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusPill() {
    Text(
        "● آفلاین",
        modifier = Modifier.clip(RoundedCornerShape(50)).background(Color(0xFF263750)).padding(horizontal = 16.dp, vertical = 9.dp),
        color = Color(0xFFFFC66D),
        fontSize = 15.sp,
        fontWeight = FontWeight.Bold
    )
}

@Composable
private fun MetricCard(title: String, value: String) {
    Column(
        modifier = Modifier.width(92.dp).clip(RoundedCornerShape(14.dp)).background(Color(0xFF0D1B31)).padding(12.dp)
    ) {
        Text(title, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
        Text(value, fontSize = 21.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun ServerCard(server: DemoServer) {
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(if (focused) Color(0xFF1C4260) else Color(0xFF14233D))
            .border(if (focused) 2.dp else 1.dp, if (focused) MaterialTheme.colorScheme.primary else Color(0xFF263A58), RoundedCornerShape(16.dp))
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(server.name, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text(server.region, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(server.status, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
