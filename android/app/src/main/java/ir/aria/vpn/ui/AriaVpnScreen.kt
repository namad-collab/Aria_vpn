package ir.aria.vpn.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
    var showPairing by remember { mutableStateOf(false) }

    LaunchedEffect(repository) {
        val initial = withContext(Dispatchers.IO) { repository.getServers() to repository.savedSubscriptionUrl() }
        servers = initial.first
        subscriptionText = initial.second.ifBlank { sampleSubscriptionUrl }
        hasSavedSubscription = initial.second.isNotBlank()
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

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(
                        onClick = {}, enabled = false,
                        modifier = Modifier.weight(1f).height(52.dp),
                        colors = ButtonDefaults.buttonColors(disabledContainerColor = Color(0xFF29415B))
                    ) { Text("اتصال", fontSize = 17.sp) }
                    Button(onClick = { showPairing = true }, modifier = Modifier.weight(1f).height(52.dp).onFocusChanged { mobileFocused = it.isFocused }, colors = ButtonDefaults.buttonColors(containerColor = if (mobileFocused) Color(0xFF1CA8C0) else MaterialTheme.colorScheme.primary)) {
                        Text("اتصال با موبایل / همگام‌سازی", fontSize = 16.sp, fontWeight = if (mobileFocused) FontWeight.Black else FontWeight.SemiBold)
                    }
                }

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
                        LazyColumn(
                            Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            items(servers, key = { it.id }) { server ->
                                ServerRow(server) {
                                    scope.launch {
                                        servers = withContext(Dispatchers.IO) { repository.removeServer(server.id) }
                                        message = "سرور حذف شد."
                                    }
                                }
                            }
                        }
                    }
                }
                Text(message, color = Color(0xFF9FB1C8), fontSize = 12.sp, maxLines = 2)
            }
        }
    }

    if (showPairing) PairingDialog(
        onDismiss = { showPairing = false },
        onImported = { updated ->
            servers = updated
            message = "فهرست سرورها از موبایل همگام‌سازی شد."
        }
    )
}

@Composable
private fun ServerRow(server: ServerConfig, onDelete: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    var deleteFocused by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (focused) Color(0xFF1B4260) else Color(0xFF172B46))
            .border(if (focused) 2.dp else 1.dp, if (focused) Color(0xFF42DCEB) else Color(0xFF2B405D), RoundedCornerShape(14.dp))
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(server.name, color = if (focused) Color(0xFFFFFFFF) else Color(0xFFE3ECF8), fontSize = if (focused) 17.sp else 16.sp, fontWeight = if (focused) FontWeight.Black else FontWeight.Bold, maxLines = 1)
            Text("${server.protocol.name}  ·  ${server.host}:${server.port}", color = Color(0xFF9FB1C8), fontSize = 12.sp, maxLines = 1)
        }
        Button(onClick = onDelete, modifier = Modifier.height(36.dp).onFocusChanged { deleteFocused = it.isFocused }, colors = ButtonDefaults.buttonColors(containerColor = if (deleteFocused) Color(0xFFD34D5D) else Color(0xFF40516B))) { Text("حذف", fontSize = 12.sp, fontWeight = if (deleteFocused) FontWeight.Black else FontWeight.SemiBold) }
    }
}
