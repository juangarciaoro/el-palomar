// Código común de la app del móvil y la del reloj: los mensajes que se mandan (docs/PLAN-v2.2.md, punto 21).
// Kotlin puro, sin Android, para poder probarlo en el ordenador.
plugins {
    alias(libs.plugins.kotlin.jvm)
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    // org.json viene en Android (móvil y reloj); aquí solo hace falta para compilar y probar.
    compileOnly(libs.org.json)
    testImplementation(libs.org.json)
    testImplementation(libs.junit)
}
