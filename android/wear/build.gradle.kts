import java.util.Properties

// App del reloj (Wear OS), docs/PLAN-v2.2.md punto 21. No habla con Firebase: pide todo al móvil
// (ver Movil.kt y el servicio reloj/ServicioReloj.kt de la app del móvil).
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

// Misma firma que la app del móvil: Wear OS solo deja que se hablen si coinciden paquete y firma.
val keystoreProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

android {
    namespace = "com.juangarciaoro.elpalomar.wear"
    compileSdk = 36

    defaultConfig {
        // El mismo paquete que la app del móvil (obligatorio para el Data Layer y para Play).
        applicationId = "com.juangarciaoro.elpalomar"
        minSdk = 30 // Wear OS 3
        targetSdk = 36
        // Play pide números distintos para el móvil y el reloj: el del reloj es el del móvil + 1.000.000.
        versionCode = 1_000_000 + (System.getenv("VERSION_CODE")?.toIntOrNull() ?: 8)
        versionName = System.getenv("VERSION_NAME")?.takeIf { it.isNotBlank() } ?: "2.0"
    }

    signingConfigs {
        if (keystoreProps.getProperty("storeFile") != null) {
            create("release") {
                storeFile = file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.findByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(project(":comun"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.kotlinx.coroutines.play.services)

    // Hablar con el móvil
    implementation(libs.play.services.wearable)

    // Pantallas (Compose para Wear OS)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.wear.compose.material3)
    implementation(libs.wear.compose.foundation)
    implementation(libs.wear.compose.navigation)

    // Tiles
    implementation(libs.wear.tiles)
    implementation(libs.wear.protolayout)
    implementation(libs.wear.protolayout.expression)
    implementation(libs.concurrent.futures.ktx)
}
