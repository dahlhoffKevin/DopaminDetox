plugins {
    alias(libs.plugins.dopamindetox.android.library)
    alias(libs.plugins.dopamindetox.android.compose)
    alias(libs.plugins.dopamindetox.android.hilt)
}

android {
    namespace = "com.dopamindetox.feature.stats"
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
}
