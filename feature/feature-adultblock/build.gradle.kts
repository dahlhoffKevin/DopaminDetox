plugins {
    alias(libs.plugins.dopamindetox.android.library)
    alias(libs.plugins.dopamindetox.android.hilt)
}

android {
    namespace = "com.dopamindetox.feature.adultblock"
}

dependencies {
    implementation(projects.core.coreData)

    implementation(libs.core.ktx)
    implementation(libs.lifecycle.process)
    implementation(libs.coroutines.android)
}
