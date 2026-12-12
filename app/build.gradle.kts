plugins {
    alias(libs.plugins.dopamindetox.android.application)
    alias(libs.plugins.dopamindetox.android.compose)
    alias(libs.plugins.dopamindetox.android.hilt)
}

android {
    namespace = "com.dopamindetox.app"

    defaultConfig {
        applicationId = "com.dopamindetox.app"
        versionCode = 2
        versionName = "0.2.0-contentfilter"
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            isMinifyEnabled = false
            // Sideload only — wir nutzen Debug-Signing für persönliche Builds.
            // Wenn du R8 später einschalten willst, bitte ProGuard-Regeln für
            // Hilt, Compose etc. ergänzen.
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    packaging {
        resources.excludes += setOf(
            "/META-INF/{AL2.0,LGPL2.1}",
            "/META-INF/DEPENDENCIES",
            "META-INF/LICENSE.md",
            "META-INF/LICENSE-notice.md",
        )
    }
}

dependencies {
    implementation(projects.core.coreUi)
    implementation(projects.core.coreData)
    implementation(projects.feature.featureFilter)
    implementation(projects.feature.featureLockdown)
    implementation(projects.feature.featureSettings)

    implementation(libs.core.ktx)
    implementation(libs.appcompat)
    // Material-XML-Library — liefert "Theme.Material3.DayNight.NoActionBar"
    // (Compose-Material3 hat KEINE XML-Styles).
    implementation(libs.material)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.runtime.ktx)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.lifecycle.runtime.compose)

    implementation(libs.hilt.navigation.compose)
    implementation(libs.navigation.compose)
    implementation(libs.coroutines.android)

    // WorkManager — wir konfigurieren in [DopaminDetoxApp] eine
    // HiltWorkerFactory, damit der @HiltWorker ReconcileWorker
    // ihre Dependencies bekommen.
    implementation(libs.work.runtime.ktx)
    implementation(libs.androidx.hilt.work)
    ksp(libs.androidx.hilt.compiler)

    // Nur CarConnection: erkennt, ob Android Auto gerade verbunden ist
    // (für die optionale Filter-Pause während der Fahrt).
    implementation(libs.car.app)

    testImplementation(libs.junit)
}
