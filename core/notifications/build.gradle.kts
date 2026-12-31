import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

android {
    namespace = "io.github.nolte.kamerplanter.core.notifications"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }

    defaultConfig {
        minSdk = 26
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    // The in-memory record store and the publisher, for the modules whose view models drive
    // the notification switch.
    testFixtures {
        enable = true
    }

    testOptions {
        managedDevices {
            localDevices {
                // Same device the app module declares, for the same reason and with the same
                // caveat: a Pixel 7a *profile*, not the physical Pixel 7a, so nothing measured
                // here is device verification. Repeated per module because the managed-device
                // block is per-project; keep the two in step.
                create("pixel7aApi36") {
                    device = "Pixel 7a"
                    apiLevel = 36
                    systemImageSource = "aosp-atd"
                }
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlin {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }
}

dependencies {
    // `api`: what a check decides about is the inbox and the care dashboard as read there.
    api(project(":core:network"))

    implementation(libs.kotlinx.serialization.json)
    // `api`: NotificationRecords takes the store, and tests hand it one of their own.
    api(libs.androidx.datastore)
    // The hourly check, also after the process ended or the phone restarted (ADR 0001).
    implementation(libs.androidx.work.runtime)
    implementation(libs.androidx.core.ktx)
    implementation(libs.kotlinx.coroutines.android)

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)

    testFixturesImplementation(libs.kotlinx.coroutines.core)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(testFixtures(project(":core:connection")))

    androidTestImplementation(libs.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.rules)
}
