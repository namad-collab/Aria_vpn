package ir.aria.vpn.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items as rowItems
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items as rowItems
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.aria.vpn.R
import ir.aria.vpn.data.ConnectionHistoryEntry
import ir.aria.vpn.data.ConnectionHistoryEntry
import ir.aria.vpn.data.ServerConfig
import ir.aria.vpn.data.ServerRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun AriaVpnScreen() {
    val context = LocalContext.current
    val repository = remember { ServerRepository(context) }
    val scope = rememberCoroutineScope()
    var servers by remember { mutableStateOf<List<ServerConfig>>(emptyList()) }
    var history by remember { mutableStateOf<List<ConnectionHistoryEntry>>(emptyList()) }
    var history by remember { mutableStateOf<List<ConnectionHistoryEntry>>(emptyList()) }
    val sampleSubscriptionUrl = "https://musicfarsifull.com/sub/aHBrXzk4ODEsMTc5NjY0MTE4OQzzmNM8Yilg"
    var subscriptionText by remember { mutableStateOf(sampleSubscriptionUrl) }
    var addFocused by remember { mutableStateOf(false) }
    var refreshFocused by remember { mutableStateOf(false) }
    var mobileFocused by remember { mutableStateOf(false) }
    var connectFocused by remember { mutableStateOf(false) }
    var inputFocused by remember { mutableStateOf(false) }
    var hasSavedSubscription by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("برای افزودن سرور، لینک یا آدرس اشتراک را وارد کنید.") }
    var isImporting by remember { mutableStateOf(false) }
    var selectedServerId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(repository) {
        val initial = withContext(Dispatchers.IO) { Triple(repository.getServers(), repository.savedSubscriptionUrl(), repository.getConnectionHistory()) }
        servers = initial.first
        subscriptionText = sampleSubscriptionUrl
        hasSavedSubscription = initial.second.isNotBlank()
        history = initial.third
    }

    fun importSubscription(refresh: Boolean) {
        val raw = subscriptionText.trim().ifBlank { if (refresh) repository.savedSubscriptionUrl() else "" }
        if (raw.isBlank() || isImporting) {
            message = if (refresh) "ابتدا یک آدرس HTTPS اشتراک اضافه کنید." else "لینک یا آدرس اشتراک را وارد کنید."
            return
        }
        isImporting = true
        scope.launch {
            try {
                val updated = withContext(Dispatchers.IO) {
                    if (refresh) repository.refreshSubscriptionUrl(raw)
                    else if (raw.startsWith("https://", ignoreCase = true)) repository.importSubscriptionUrl(raw)
                    else repository.importSubscription(raw)
                }
                servers = updated
                history = withContext(Dispatchers.IO) { repository.rememberConnectionInput(raw) }
                if (raw.startsWith("https://", ignoreCase = true)) { subscriptionText = raw; hasSavedSubscription = true } else if (!refresh) subscriptionText = ""
                message = if (refresh) "اشتراک بروزرسانی شد؛ " + updated.size + " سرور در فهرست است." else "ورودی با موفقیت اضافه شد؛ " + updated.size + " سرور در فهرست است."
            } catch (error: Exception) {
                message = error.message?.take(140) ?: "عملیات ناموفق بود؛ لینک را بررسی کنید."
            } finally { isImporting = false }
        }
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Surface(Modifier.fillMaxSize(), color = Color(0xFF081426)) {
            Column(
                Modifier.fillMaxSize().padding(horizontal = 30.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Card(
                    Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF142B49))
                ) {
                    Row(
                        Modifier.fillMaxWidth().height(124.dp).padding(horizontal = 22.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(18.dp)
                    ) {
                        Image(
                            painter = painterResource(R.drawable.ic_aria_logo),
                            contentDescription = "لوگوی Aria VPN",
                            modifier = Modifier.height(86.dp),
                            contentScale = ContentScale.Fit
                        )
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("ARIA VPN", color = Color(0xFF42DCEB), fontSize = 25.sp, fontWeight = FontWeight.Black, letterSpacing = 2.sp)
                            Text("وضعیت اتصال", color = Color(0xFFB7C8DE), fontSize = 14.sp)
                            Text("هنوز متصل نشده‌اید", color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                            Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                                Text("دانلود: --", color = Color(0xFF8FC7D8), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                Text("آپلود: --", color = Color(0xFF8FC7D8), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        Text(
                            "● آفلاین",
                            Modifier.clip(RoundedCornerShape(50)).background(Color(0xFF263750)).padding(horizontal = 18.dp, vertical = 10.dp),
                            color = Color(0xFFFFC66D), fontSize = 16.sp, fontWeight = FontWeight.Bold
                        )
                    }
                }

                Button(
                    onClick = { message = "برای اتصال واقعی، موتور VPN هنوز باید به برنامه اضافه شود." },
                    enabled = false,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    colors = ButtonDefaults.buttonColors(disabledContainerColor = Color(0xFF29415B))
                ) { Text("اتصال  ·  موتور اتصال در حال تکمیل", fontSize = 16.sp) }

                OutlinedTextField(
                    value = subscriptionText,
                    onValueChange = { subscriptionText = it },
                    modifier = Modifier.fillMaxWidth().onFocusChanged { inputFocused = it.isFocused },
                    minLines = 1, maxLines = 2,
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Color(0xFF42DCEB), unfocusedBorderColor = Color(0xFF425875), focusedLabelColor = Color(0xFF42DCEB), cursorColor = Color(0xFF42DCEB)),
                    label = { Text("آدرس اشتراک یا لینک سرور", fontWeight = if (inputFocused) FontWeight.Bold else FontWeight.Normal) },
                    placeholder = { Text("https://… یا vmess:// ، vless:// ، trojan:// ، ss:// ، ssh://") }
                )

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(
                        onClick = { importSubscription(false) },
                        enabled = subscriptionText.isNotBlank() && !isImporting,
                        modifier = Modifier.weight(1f).height(46.dp).onFocusChanged { addFocused = it.isFocused },
                        colors = ButtonDefaults.buttonColors(containerColor = if (addFocused) Color(0xFF38A6C8) else MaterialTheme.colorScheme.primary)
                    ) { Text(if (isImporting) "در حال پردازش..." else "افزودن اشتراک", fontWeight = if (addFocused) FontWeight.Black else FontWeight.SemiBold) }
                    Button(
                        onClick = { importSubscription(true) },
                        enabled = (subscriptionText.trim().startsWith("https://", ignoreCase = true) || hasSavedSubscription) && !isImporting,
                        modifier = Modifier.weight(1f).height(46.dp).onFocusChanged { refreshFocused = it.isFocused },
                        colors = ButtonDefaults.buttonColors(containerColor = if (refreshFocused) Color(0xFF25A9B5) else Color(0xFF176B78))
                    ) { Text("بروزرسانی لینک اشتراک", fontWeight = if (refreshFocused) FontWeight.Black else FontWeight.SemiBold) }
                }

                Row(Modifier.fillMaxWidth().padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("تاریخچه لینک‌ها و کدها", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    Text("  ·  " + history.size, color = Color(0xFF8FA7C4), fontSize = 13.sp)
                }
                Card(
                    Modifier.fillMaxWidth().height(76.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF101F35))
                ) {
                    if (history.isEmpty()) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("تاریخچه مستقل از اشتراک من؛ لینک‌ها و کدهای استفاده‌شده اینجا می‌مانند.", color = Color(0xFF9FB1C8), fontSize = 12.sp)
                        }
                    } else {
                        LazyRow(
                            modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            rowItems(history, key = { it.id }) { entry ->
                                HistoryTile(
                                    entry = entry,
                                    onSelect = {
                                        subscriptionText = entry.input
                                        message = "ورودی از تاریخچه انتخاب شد؛ برای بارگذاری از دکمه افزودن استفاده کنید."
                                    },
                                    onDelete = {
                                        scope.launch {
                                            history = withContext(Dispatchers.IO) { repository.removeConnectionHistory(entry.id) }
                                            message = "مورد از تاریخچه حذف شد؛ فهرست اشتراک‌ها تغییری نکرد."
                                        }
                                    }
                                )
                            }
                        }
                    }
                }

                Row(Modifier.fillMaxWidth().padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("لوکیشن‌های اشتراک من", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    Text("  ·  ${servers.size}", color = Color(0xFF8FA7C4), fontSize = 15.sp)
                }

                Card(
                    Modifier.fillMaxWidth().weight(1f),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF101F35))
                ) {
                    if (servers.isEmpty()) {
                        Column(
                            Modifier.fillMaxSize().padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text("هنوز اشتراکی اضافه نشده است", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                            Text("لینک اشتراک را در کادر بالا وارد کنید.", color = Color(0xFF9FB1C8), fontSize = 14.sp)
                        }
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(7),
                            modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(9.dp),
                            horizontalArrangement = Arrangement.spacedBy(9.dp)
                        ) {
                            items(servers, key = { it.id }) { server ->
                                ServerTile(
                                    server = server,
                                    selected = selectedServerId == server.id,
                                    onConnect = {
                                        selectedServerId = server.id
                                        message = "لوکیشن انتخاب شد؛ موتور اتصال واقعی هنوز یکپارچه نشده است."
                                    }
                                )
                            }
                        }
                    }
                }
                Text(message, color = Color(0xFF9FB1C8), fontSize = 12.sp, maxLines = 2)
            }
        }
    }

}

@Composable
private fun HistoryTile(entry: ConnectionHistoryEntry, onSelect: () -> Unit, onDelete: () -> Unit) {
    Card(
        onClick = onSelect,
        modifier = Modifier.width(230.dp).height(58.dp),
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF1A304C))
    ) {
        Row(
            Modifier.fillMaxSize().padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
                Text(entry.label, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                Text(if (entry.kind == "subscription") "لینک اشتراک" else "کانفیگ مستقل", color = Color(0xFF9FB1C8), fontSize = 9.sp)
            }
            TextButton(onClick = onDelete, contentPadding = PaddingValues(2.dp)) {
                Text("حذف", color = Color(0xFFFF8A8A), fontSize = 10.sp)
            }
        }
    }
}

@Composable
private fun ServerTile(server: ServerConfig, selected: Boolean, onConnect: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    var buttonFocused by remember { mutableStateOf(false) }
    Card(
        modifier = Modifier.fillMaxWidth().height(112.dp)
            .border(
                if (focused || selected) 2.dp else 1.dp,
                if (focused || selected) Color(0xFF42DCEB) else Color(0xFF2B405D),
                RoundedCornerShape(13.dp)
            )
            .onFocusChanged { focused = it.isFocused },
        shape = RoundedCornerShape(13.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (focused || selected) Color(0xFF1B4260) else Color(0xFF172B46)
        )
    ) {
        Column(
            Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 7.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(server.name, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                Text(server.protocol.name, color = Color(0xFF9FB1C8), fontSize = 10.sp, maxLines = 1)
            }
            Button(
                onClick = onConnect,
                modifier = Modifier.fillMaxWidth().height(34.dp).onFocusChanged { buttonFocused = it.isFocused },
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                colors = ButtonDefaults.buttonColors(containerColor = if (buttonFocused || selected) Color(0xFF1CA8C0) else Color(0xFF40516B))
            ) { Text("اتصال", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
        }
    }
}
