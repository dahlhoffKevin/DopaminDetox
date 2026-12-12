package com.dopamindetox.feature.settings.installedapps

/**
 * Schmales Domain-Modell für eine installierte App, die der Nutzer als
 * blockierbar sehen soll. Wir reichen bewusst keinen Drawable durch —
 * Icons lädt die UI lazy via [android.content.pm.PackageManager], damit
 * der State-Container leichtgewichtig bleibt.
 */
data class InstalledApp(
    val packageName: String,
    val label: String,
)
