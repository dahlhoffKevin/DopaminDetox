plugins {
    alias(libs.plugins.dopamindetox.android.library)
    alias(libs.plugins.dopamindetox.android.hilt)
}

android {
    namespace = "com.dopamindetox.core.data"
}

// Room-Schema-Export aktivieren — landet unter schemas/ und sollte
// ab Phase 3 (Migrationen) ins Repo eingecheckt werden.
ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
    arg("room.incremental", "true")
}

dependencies {
    implementation(libs.core.ktx)
    implementation(libs.coroutines.android)

    // Room
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)

    // DataStore
    implementation(libs.datastore.preferences)

    // Security (Phase 3): EncryptedSharedPreferences + MasterKey für
    // PassphraseStore. AES256_GCM + Android KeyStore unter der Haube.
    implementation(libs.security.crypto)
}
