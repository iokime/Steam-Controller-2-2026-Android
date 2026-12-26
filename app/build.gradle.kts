plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

val keyPath = System.getenv("PADORBIT_KEYSTORE")
val password = System.getenv("PADORBIT_STORE_PASSWORD")
val keyAliasName = System.getenv("PADORBIT_ALIAS") ?: "upload"
val coffee = if (providers.gradleProperty("distribution").orNull == "github") "iokime" else ""

android {
    namespace = "io.github.iokime.padorbit"
    compileSdk = 36
    defaultConfig {
        applicationId = "io.github.iokime.padorbit"
        minSdk = 31
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0-beta1"
        ndk { abiFilters += listOf("arm64-v8a", "x86_64") }
        buildConfigField("String", "COFFEE_HANDLE", "\"$coffee\"")
    }
    signingConfigs {
        if (keyPath != null && password != null) create("upload") {
            storeFile = file(keyPath)
            storePassword = password
            keyAlias = keyAliasName
            keyPassword = System.getenv("PADORBIT_KEY_PASSWORD") ?: password
        }
    }
    buildTypes {
        debug { applicationIdSuffix = ".debug" }
        release {
            signingConfig = signingConfigs.findByName("upload")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true; buildConfig = true }
    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all {
            it.systemProperty("robolectric.dependency.repo.url", "https://repo.maven.apache.org/maven2")
            it.maxHeapSize = "2g"
        }
    }
    packaging { resources.excludes += "/META-INF/{AL2.0,LGPL2.1}" }
}

dependencies {
    implementation("com.github.MuntashirAkon:libadb-android:3.1.1")
    implementation("org.conscrypt:conscrypt-android:2.10.0")
    implementation("org.bouncycastle:bcpkix-jdk15to18:1.81")
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.kotlinx.coroutines.android)
    testImplementation(libs.kotlinx.serialization.json)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation("org.robolectric:robolectric:4.16")
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation("androidx.compose.ui:ui-test-junit4")
}
