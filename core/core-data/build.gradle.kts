plugins {
    alias(libs.plugins.dopamindetox.android.library)
    alias(libs.plugins.dopamindetox.android.hilt)
}

android {
    namespace = "com.dopamindetox.core.data"
}

dependencies {
    implementation(libs.core.ktx)
    implementation(libs.coroutines.android)

    api(libs.datastore.preferences)

    implementation(libs.security.crypto)
}
