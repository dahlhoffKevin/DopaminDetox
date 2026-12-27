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
    // Die Oberfläche zeigt den Filterstatus und löst Aktionen über den
    // ProtectionManager aus; die Code-Prüfung passiert dort, nicht in der UI.
    implementation(projects.feature.featureFilter)
    implementation(projects.feature.featureLockdown)

    implementation(libs.core.ktx)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.runtime.ktx)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.coroutines.android)
    implementation(libs.hilt.navigation.compose)
    implementation(libs.navigation.compose)
}
