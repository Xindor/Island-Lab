plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "studio.evk.islandlab"
    compileSdk = 37
    bundle.language.enableSplit = false
    defaultConfig {
        applicationId = "studio.evk.islandlab"
        minSdk = 34
        targetSdk = 37
        versionCode = 20
        versionName = "0.14.0"
    }
    buildTypes {
        getByName("release") {
            isDebuggable = false
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "prototype.pro")
        }
        create("prototype") {
            initWith(getByName("release"))
            matchingFallbacks += "release"
            signingConfig = signingConfigs.getByName("debug")
        }
    }
    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.08.00"))
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.core:core-ktx:1.17.0")
    val miuix = "0.9.4"
    for (module in listOf("ui", "preference", "squircle", "blur", "nav")) {
        implementation("top.yukonga.miuix.kmp:miuix-$module-android:$miuix")
    }
    testImplementation("junit:junit:4.13.2")
}
