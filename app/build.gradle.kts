plugins {
    id("com.android.application") version "8.7.3"
    id("org.jetbrains.kotlin.android") version "2.0.21"
    id("org.jetbrains.kotlin.plugin.compose") version "2.0.21"
}
android {
    namespace = "kg.tabls"
    compileSdk = 35
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    ndkVersion = "27.2.12479018"
    defaultConfig {
        applicationId = "kg.tabls"
        minSdk = 26
        targetSdk = 35
        versionCode = 13
        versionName = "1.5.0"
    }
    val releaseKey = System.getenv("TABLS_STORE")
    if (!releaseKey.isNullOrBlank()) {
        signingConfigs.create("privateRelease") {
            storeFile = file(releaseKey)
            storePassword = System.getenv("TABLS_STORE_PASS")
            keyAlias = "tabls"
            keyPassword = System.getenv("TABLS_STORE_PASS")
        }
    }
    buildTypes {
        debug { applicationIdSuffix = ".preview" }
        release {
            isDebuggable = false
            if (!releaseKey.isNullOrBlank()) signingConfig = signingConfigs.getByName("privateRelease")
        }
    }
    sourceSets.getByName("test").java.srcDir("../tests")
    buildFeatures { compose = true }
    externalNativeBuild { cmake { path = file("src/main/cpp/CMakeLists.txt"); version = "3.22.1" } }
}
dependencies {
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.activity:activity-compose:1.10.0")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.foundation:foundation")
}
