package com.dopamindetox.feature.lockdown

import android.app.admin.DeviceAdminReceiver
import android.content.Context
import android.content.Intent

/**
 * Device-Admin-Receiver, der per ADB zum Device Owner gemacht wird.
 *
 * Er selbst tut nichts: Alle Richtlinien setzt der [DevicePolicyEnforcer].
 * Android braucht den Receiver nur als "Admin-Komponente", unter der die
 * Richtlinien laufen.
 */
class ProtectionAdminReceiver : DeviceAdminReceiver() {

    override fun onDisableRequested(context: Context, intent: Intent): CharSequence =
        "Der Schutz lässt sich nur in DopaminDetox mit einem Notfallcode aufheben."
}
