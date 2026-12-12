plugins {
    alias(libs.plugins.dopamindetox.android.library)
    alias(libs.plugins.dopamindetox.android.compose)
}

android {
    namespace = "com.dopamindetox.core.ui"
}

dependencies {
    implementation(libs.core.ktx)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.runtime.ktx)
}
