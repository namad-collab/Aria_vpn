package ir.aria.vpn.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import com.google.zxing.BarcodeFormat
import com.google.zxing.MultiFormatWriter
import ir.aria.vpn.data.ServerConfig
import ir.aria.vpn.data.ServerRepository
import ir.aria.vpn.sync.PairingApiClient
import ir.aria.vpn.sync.PairingCrypto
import ir.aria.vpn.sync.TvPairingSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

@Composable
fun PairingDialog(onDismiss: () -> Unit, onImported: (List<ServerConfig>) -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val api = remember { PairingApiClient(context) }
    val repository = remember { ServerRepository(context) }
    val saved = remember { api.savedSettings() }
    val scope = rememberCoroutineScope()

    var workerUrl by remember { mutableStateOf(DEFAULT_WORKER_URL) }
    var session by remember { mutableStateOf<TvPairingSession?>(null) }
    var aesKey by remember { mutableStateOf<ByteArray?>(null) }
    var confirmationCode by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf("نشانی HTTPS سرویس Aria VPN را وارد کنید؛ همین نشانی پنل وب موبایل را هم میزبانی می‌کند.") }
    var busy by remember { mutableStateOf(false) }
    var startFocused by remember { mutableStateOf(false) }
    var receiveFocused by remember { mutableStateOf(false) }
    var newSessionFocused by remember { mutableStateOf(false) }
    var workerUrlFocused by remember { mutableStateOf(false) }

    val latestAesKey by rememberUpdatedState(aesKey)
    val latestSession by rememberUpdatedState(session)
    DisposableEffect(Unit) {
        onDispose {
            latestAesKey?.let { PairingCrypto.clearKey(it) }
            latestSession?.keyPair?.destroy()
        }
    }

    LaunchedEffect(session?.pairingId, aesKey) {
        val active = session ?: return@LaunchedEffect
        if (aesKey != null) return@LaunchedEffect
        while (true) {
            if (System.currentTimeMillis() / 1000 >= active.expiresAt) {
                message = "مهلت این نشست تمام شد. یک کد تازه بسازید."
                break
            }
            try {
                val status = withContext(Dispatchers.IO) { api.status(active) }
                if (status.claimed && status.mobilePublicKey != null) {
                    val derived = withContext(Dispatchers.Default) {
                        PairingCrypto.deriveAesKey(active.keyPair.privateKey, status.mobilePublicKey, active.pairingId)
                    }
                    aesKey = derived
                    confirmationCode = withContext(Dispatchers.Default) { PairingCrypto.confirmationCode(derived) }
                    message = "موبایل متصل شد. کد تأیید را در هر دو دستگاه مقایسه کنید."
                    break
                }
            } catch (error: Exception) {
                message = error.message ?: "بررسی وضعیت جفت‌سازی ناموفق بود."
            }
            delay(2000)
        }
    }

    fun startPairing() {
        if (busy) return
        busy = true
        message = "در حال ساخت نشست امن..."
        scope.launch {
            try {
                session?.keyPair?.destroy()
                aesKey?.let { PairingCrypto.clearKey(it) }
                session = null
                aesKey = null
                confirmationCode = null
                session = withContext(Dispatchers.IO) { api.createSession(workerUrl, workerUrl) }
                message = "کد و QR ساخته شد. یکی از دو روش را با موبایل انجام دهید."
            } catch (error: Exception) {
                message = error.message ?: "ساخت نشست ناموفق بود."
            } finally {
                busy = false
            }
        }
    }

    fun receiveSync() {
        val active = session ?: return
        val key = aesKey ?: return
        if (busy) return
        busy = true
        scope.launch {
            var plaintext: ByteArray? = null
            try {
                val payload = withContext(Dispatchers.IO) { api.download(active) }
                require(payload.schemaVersion == 1) { "نسخه اطلاعات همگام‌سازی پشتیبانی نمی‌شود." }
                plaintext = withContext(Dispatchers.Default) {
                    PairingCrypto.decrypt(PairingCrypto.EncryptedPayload(payload.ciphertext, payload.nonce), key, active.pairingId)
                }
                val root = JSONObject(String(plaintext!!, Charsets.UTF_8))
                require(root.optInt("schema_version") == 1) { "ساختار اطلاعات همگام‌سازی معتبر نیست." }
                val entries = root.optJSONArray("servers")
                val links = if (entries == null) emptyList() else (0 until entries.length()).mapNotNull { index ->
                    entries.optJSONObject(index)?.optString("share_uri")?.takeIf { it.isNotBlank() }
                }
                require(links.isNotEmpty()) { "در اطلاعات دریافتی لینکی وجود ندارد." }
                val updated = withContext(Dispatchers.IO) {
                    repository.importSubscription(links.joinToString("\n"), source = "mobile-sync")
                }
                onImported(updated)
                message = "${links.size} ورودی دریافت و در حافظه رمزنگاری‌شده تلویزیون ذخیره شد."
                PairingCrypto.clearKey(key)
                aesKey = null
                active.keyPair.destroy()
                session = null
                confirmationCode = null
            } catch (error: Exception) {
                message = error.message ?: "دریافت یا رمزگشایی اطلاعات ناموفق بود."
            } finally {
                plaintext?.fill(0)
                busy = false
            }
        }
    }

    LaunchedEffect(session?.pairingId, aesKey) {
        val active = session ?: return@LaunchedEffect
        if (aesKey == null) return@LaunchedEffect
        message = "کد تأیید آماده است؛ منتظر ارسال اطلاعات از موبایل..."
        while (session?.pairingId == active.pairingId && aesKey != null) {
            try {
                withContext(Dispatchers.IO) { api.download(active) }
                receiveSync()
                break
            } catch (error: Exception) {
                if (error.message == "sync_empty") {
                    delay(1800)
                } else {
                    message = error.message ?: "دریافت اطلاعات از موبایل ناموفق بود."
                    delay(2500)
                }
            }
        }
    }

    val activeSession = session
    val qrBitmap = remember(activeSession?.pairingId) {
        activeSession?.let { runCatching { createQrBitmap(api.qrUrl(it)) }.getOrNull() }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        title = { Text("اتصال موبایل به تلویزیون") },
        text = {
            Column(
                modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (activeSession == null) {
                    Text("پنل موبایل و سرویس همگام‌سازی Aria VPN:\n$DEFAULT_WORKER_URL")
                    Text("کد و QR به یک نشست مشترک متصل می‌شوند؛ ورود دستی کد هم امکان‌پذیر است.")
                    OutlinedTextField(
                        value = workerUrl, onValueChange = { workerUrl = it },
                        modifier = Modifier.fillMaxWidth().onFocusChanged { workerUrlFocused = it.isFocused }, singleLine = true,
                        label = { Text("نشانی سرویس و پنل وب Aria VPN", fontWeight = if (workerUrlFocused) FontWeight.Bold else FontWeight.Normal) },
                        placeholder = { Text("https://aria-vpn-sync.your-subdomain.workers.dev") }
                    )
                    Button(
                        onClick = ::startPairing,
                        enabled = !busy && workerUrl.isNotBlank(),
                        modifier = Modifier.fillMaxWidth().onFocusChanged { startFocused = it.isFocused },
                        colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = if (startFocused) Color(0xFF159CB7) else MaterialTheme.colorScheme.primary)
                    ) { Text(if (busy) "در حال آماده‌سازی..." else "ساخت کد و QR", fontWeight = if (startFocused) FontWeight.Black else FontWeight.SemiBold) }
                } else {
                    Text("در صفحه وب موبایل فقط همین کد ۸ رقمی را وارد کنید؛ نیازی به شناسه نشست نیست.")
                    Text("کد اتصال", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        activeSession.code,
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center,
                        fontSize = 34.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 7.sp
                    )
                    Spacer(Modifier.height(2.dp))
                    Text("روش دوم: QR را با دوربین موبایل اسکن کنید.")
                    qrBitmap?.let {
                        Image(
                            bitmap = it.asImageBitmap(),
                            contentDescription = "کد QR اتصال موبایل",
                            modifier = Modifier.align(Alignment.CenterHorizontally)
                                .size(220.dp).background(Color.White).padding(8.dp)
                        )
                    } ?: Text("ساخت QR ناموفق بود؛ از ورود دستی استفاده کنید.")
                    confirmationCode?.let { code ->
                        Text("کد تأیید مشترک", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            code, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
                            fontSize = 30.sp, fontWeight = FontWeight.Bold, letterSpacing = 6.sp
                        )
                        Text("فقط در صورت یکسان بودن کد با موبایل، دریافت اطلاعات را تأیید کنید.")
                        Button(onClick = ::receiveSync, enabled = !busy, modifier = Modifier.fillMaxWidth().onFocusChanged { receiveFocused = it.isFocused }, colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = if (receiveFocused) Color(0xFF159CB7) else MaterialTheme.colorScheme.primary)) {
                            Text(if (busy) "در حال دریافت..." else "دریافت دستی اطلاعات", fontWeight = if (receiveFocused) FontWeight.Black else FontWeight.SemiBold)
                        }
                    }
                    Button(onClick = ::startPairing, enabled = !busy, modifier = Modifier.fillMaxWidth().onFocusChanged { newSessionFocused = it.isFocused }, colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = if (newSessionFocused) Color(0xFF159CB7) else MaterialTheme.colorScheme.primary)) {
                        Text("ساخت نشست جدید", fontWeight = if (newSessionFocused) FontWeight.Black else FontWeight.SemiBold)
                    }
                }
                Text(message, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("بستن") } }
    )
}

private fun createQrBitmap(value: String): Bitmap {
    val size = 420
    val matrix = MultiFormatWriter().encode(value, BarcodeFormat.QR_CODE, size, size)
    val pixels = IntArray(size * size)
    for (y in 0 until size) for (x in 0 until size) {
        pixels[y * size + x] = if (matrix[x, y]) android.graphics.Color.BLACK else android.graphics.Color.WHITE
    }
    return Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).apply {
        setPixels(pixels, 0, size, 0, 0, size, size)
    }
}

private const val DEFAULT_WORKER_URL = "https://aria-vpn-sync.hpksoftware.workers.dev"
