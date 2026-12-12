package com.dopamindetox.feature.cooldown.ui.reconfirm

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.dopamindetox.core.ui.theme.DopaminDetoxTheme
import dagger.hilt.android.AndroidEntryPoint

/**
 * Notification-Tap-Target für fällige Pending Changes.
 *
 * Wird vom [com.dopamindetox.feature.cooldown.notification.CooldownNotifier]
 * mit `extra_pending_id` als Long-Extra gestartet. Das Extra liest das
 * [ReConfirmViewModel] aus dem SavedStateHandle.
 *
 * Theme = `Theme.DopaminDetox.Cooldown` (fullscreen, transparent system
 * bars, keine Animation) — passend zur "rituellen" Friction-Ästhetik der
 * Shield-Activity, ohne dass wir feature-blocking-Ressourcen referenzieren
 * müssen.
 *
 * `singleInstance + excludeFromRecents + taskAffinity=""` (Manifest) sorgt
 * dafür, dass die Activity nicht im App-Switcher landet und ein zweiter
 * Tap auf die Notification nicht eine neue Instance stackt.
 */
@AndroidEntryPoint
class ReConfirmActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            DopaminDetoxTheme {
                ReConfirmScreen(onFinish = { finish() })
            }
        }
    }
}
