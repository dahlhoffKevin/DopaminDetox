plugins {
    alias(libs.plugins.dopamindetox.android.library)
    alias(libs.plugins.dopamindetox.android.compose)
    alias(libs.plugins.dopamindetox.android.hilt)
}

android {
    namespace = "com.dopamindetox.feature.settings"
}

dependencies {
    implementation(projects.core.coreUi)
    implementation(projects.core.coreData)
    // feature-settings stellt jede aufweichende Setting-Aktion über den
    // CooldownManager — daher die Abhängigkeit. Strenggenommen wäre ein
    // separates `feature-cooldown:domain` reiner, aber bei einem Modul
    // mit ~10 Klassen ist die Trennung Overhead.
    implementation(projects.feature.featureCooldown)
    // Phase 4d: feature-settings injiziert AdultBlockController, um die
    // VPN-Permission-Recovery-Card zu rendern (permissionMissing-StateFlow
    // lesen, retryAfterRegrant() nach erfolgreichem Re-Grant rufen).
    // Konsistent zur feature-cooldown-Anbindung der direkte Modul-Pfad.
    implementation(projects.feature.featureAdultblock)

    implementation(libs.core.ktx)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.runtime.ktx)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.coroutines.android)
    implementation(libs.hilt.navigation.compose)
    implementation(libs.navigation.compose)
}
