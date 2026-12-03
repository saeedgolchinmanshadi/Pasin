import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

val releaseSigning = Properties()
val releaseSigningFile = file(System.getProperty("user.home") + "/.config/pasin/signing/signing.properties")
if (releaseSigningFile.isFile) {
    releaseSigningFile.inputStream().use { releaseSigning.load(it) }
}

android {
    namespace = "com.saeedgolchin.pasin"
    compileSdk = 35
    // QA can target the actual signed release, without changing production code.
    testBuildType = providers.gradleProperty("pasinTestBuildType").orElse("debug").get()

    defaultConfig {
        applicationId = "com.saeedgolchin.pasin"
        minSdk = 26
        targetSdk = 35
        testInstrumentationRunner = "com.saeedgolchin.pasin.PasinSmokeInstrumentation"
        versionCode = 22
        versionName = "1.7.6"
        setProperty("archivesBaseName", "Pasin-$versionName")
        val feed = providers.gradleProperty("pasinUpdateFeedUrl").orElse("").get()
        require(feed.isEmpty() || (feed.startsWith("https://") && feed.matches(Regex("[A-Za-z0-9:/._%?=&-]+")))) { "Use an HTTPS update manifest URL" }
        buildConfigField("String", "PASIN_UPDATE_FEED_URL", "\"$feed\"")
    }

    signingConfigs {
        if (releaseSigningFile.isFile) create("pasinRelease") {
            storeFile = file(releaseSigning.getProperty("storeFile"))
            storePassword = releaseSigning.getProperty("storePassword")
            keyAlias = releaseSigning.getProperty("keyAlias")
            keyPassword = releaseSigning.getProperty("keyPassword")
            enableV1Signing = true
            enableV2Signing = true
            enableV3Signing = true
        }
    }

    buildTypes {
        release {
            if (releaseSigningFile.isFile) signingConfig = signingConfigs.getByName("pasinRelease")
            isDebuggable = false
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        aidl = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.10.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")

    val room = "2.6.1"
    implementation("androidx.room:room-runtime:$room")
    implementation("androidx.room:room-ktx:$room")
    ksp("androidx.room:room-compiler:$room")

    testImplementation("junit:junit:4.13.2")
    debugImplementation("androidx.compose.ui:ui-tooling")
}
