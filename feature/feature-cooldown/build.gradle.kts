plugins {
    alias(libs.plugins.dopamindetox.android.library)
    alias(libs.plugins.dopamindetox.android.compose)
    alias(libs.plugins.dopamindetox.android.hilt)
}

android {
    namespace = "com.dopamindetox.feature.cooldown"
}

dependencies {
    implementation(projects.core.coreUi)
    implementation(projects.core.coreData)

    implementation(libs.core.ktx)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.runtime.ktx)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.coroutines.android)
    implementation(libs.hilt.navigation.compose)
    implementation(libs.navigation.compose)

    // WorkManager mit Hilt-Worker-Factory — Cooldown-Notifications werden
    // per OneTimeWorkRequest geschedult (24h/48h), plus ein täglicher
    // Expiration-Worker für >7 Tage alte Pendings.
    implementation(libs.work.runtime.ktx)
    implementation(libs.androidx.hilt.work)
    ksp(libs.androidx.hilt.compiler)
}
