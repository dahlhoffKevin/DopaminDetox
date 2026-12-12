package com.dopamindetox.feature.cooldown.ui.reconfirm

import android.content.Context
import android.content.Intent
import com.dopamindetox.feature.cooldown.notification.CooldownNotifier

/**
 * Convenience-Helper, um die [ReConfirmActivity] auch aus anderen Modulen
 * (z.B. der Settings-UI, beim Tap auf einen fälligen Pending) zu öffnen.
 *
 * Identisch zum PendingIntent, den die Notification baut — wir setzen die
 * gleichen Flags (`NEW_TASK | CLEAR_TOP`), damit die Activity in ihrem
 * eigenen Task läuft und nicht hinter den Caller im Backstack stackt.
 */
fun Context.openReConfirm(pendingId: Long) {
    val intent = Intent(this, ReConfirmActivity::class.java).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        putExtra(CooldownNotifier.EXTRA_PENDING_ID, pendingId)
    }
    startActivity(intent)
}
