package ir.aria.vpn.vpn

import android.content.Intent
import android.net.VpnService
import android.os.IBinder

/**
 * Registration point only. No tunnel is established in this milestone.
 * The real engine integration will add foreground notification, packet routing,
 * traffic accounting, lifecycle recovery, and revoke handling together.
 */
class AriaVpnService : VpnService() {
    override fun onBind(intent: Intent?): IBinder? = super.onBind(intent)

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        stopSelf(startId)
        return START_NOT_STICKY
    }
}
