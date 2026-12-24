plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "dev.cleancompress"
    compileSdk = 35

    defaultConfig {
        minSdk = 23
        consumerProguardFiles("consumer-rules.pro")
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "consumer-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    testOptions {
        unitTests.isReturnDefaultValues = false
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        freeCompilerArgs.add("-Xexplicit-api=warning")
    }
}

dependencies {
    // Coroutines for suspend APIs and dispatcher switching (aligned with Kotlin 2.1.20)
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")

    // Standard AndroidX EXIF reader/writer supporting JPEG, PNG (eXIf), and WebP (VP8X)
    implementation("androidx.exifinterface:exifinterface:1.4.2")

    // Unit testing (pure JVM; no Robolectric or mocking library required)
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.10.2")
}
