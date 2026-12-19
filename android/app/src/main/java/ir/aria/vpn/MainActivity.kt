package ir.aria.vpn

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import ir.aria.vpn.ui.AriaVpnScreen
import ir.aria.vpn.ui.theme.AriaVpnTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { AriaVpnTheme { AriaVpnScreen() } }
    }
}
