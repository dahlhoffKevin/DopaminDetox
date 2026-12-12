plugins {
    alias(libs.plugins.dopamindetox.android.library)
    alias(libs.plugins.dopamindetox.android.compose)
    alias(libs.plugins.dopamindetox.android.hilt)
}

android {
    namespace = "com.dopamindetox.feature.blocking"
}

dependencies {
    implementation(projects.core.coreUi)
    implementation(projects.core.coreData)
    // Phase 4e: AppMonitorService injiziert AdultBlockController, um den
    // VPN-Settings-Hijack zu entscheiden (Grace-Period, Intent-Flag,
    // PermissionMissing). VpnSettingsHijackActivity sitzt logisch in
    // feature-adultblock; wir referenzieren sie hier per ::class.java
    // beim startActivity-Aufruf. Strenggenommen wäre eine Interface-
    // Abstraktion in core-data sauberer; bei einem Modul mit 5 Klassen
    // direkter Modul-Pfad.
    implementation(projects.feature.featureAdultblock)

    implementation(libs.core.ktx)
    // Material-XML-Library — liefert das Parent-Theme für ShieldActivity
    // ("Theme.Material3.DayNight.NoActionBar").
    implementation(libs.material)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.runtime.ktx)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.hilt.navigation.compose)
    implementation(libs.coroutines.android)
}
