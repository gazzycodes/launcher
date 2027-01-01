plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.urujlabs.unplain"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.urujlabs.unplain"
        minSdk = 26
        targetSdk = 36
        // Cloud builds number themselves, so the phone sees each one as a newer version.
        val build = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 7
        versionCode = build
        versionName = "0.1.$build"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        create("fixed") {
            // The cloud build passes the permanent key (tools/signing/key.sh), so every build installs over the last one.
            System.getenv("LAUNCHER_KEYSTORE")?.let {
                storeFile = file(it); storePassword = System.getenv("LAUNCHER_STORE_PASSWORD") ?: "android"
                keyAlias = "launcher"; keyPassword = storePassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = if (System.getenv("LAUNCHER_KEYSTORE") != null) signingConfigs.getByName("fixed") else signingConfigs.getByName("debug")
        }
        debug { applicationIdSuffix = ".debug" }
    }

    // One source, two versions. "open" is for F-Droid and GitHub: everything is free and no payment library is inside. "play" is for Google Play.
    flavorDimensions += "store"
    productFlavors { create("open") { dimension = "store"; isDefault = true }; create("play") { dimension = "store" } }

    buildFeatures { compose = true; buildConfig = true }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
    packaging { resources.excludes += "/META-INF/{AL2.0,LGPL2.1}" }
    // no list of libraries in Google's own encrypted form inside the app: anyone can build the same file from the source
    dependenciesInfo { includeInApk = false; includeInBundle = false }
    lint { checkReleaseBuilds = false }
}

dependencies {
    implementation(project(":core"))
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.androidx.core.ktx)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.zxing.core)
    implementation(libs.shizuku.api)
    implementation(libs.shizuku.provider)
    "playImplementation"(libs.billing)

    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.rules)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.uiautomator)
}
