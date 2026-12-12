package com.dopamindetox.core.data.model

/**
 * Paketnamen, die an mehreren Stellen (VPN-Tunnel, Device-Owner-Richtlinien)
 * gleich behandelt werden müssen.
 */
object ExemptPackages {

    /**
     * Android Auto prüft, ob ein VPN aktiv ist, und verweigert dann die
     * Verbindung. Diese Pakete laufen deshalb **am Tunnel vorbei**
     * (`addDisallowedApplication`). Sie zeigen selbst keine
     * Webinhalte an, der Filter für alle anderen Apps bleibt aktiv.
     */
    val ANDROID_AUTO: Set<String> = setOf(
        "com.google.android.projection.gearhead",
    )

    /** Brick (App-Sperre per NFC). */
    const val BRICK: String = "com.brickllc.brick"

    /** Chrome, für die verwalteten Richtlinien (SafeSearch, URL-Sperrliste, kein DoH). */
    const val CHROME: String = "com.android.chrome"
}
