plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// The public ingest DSN is shared with Roku. CI can select a TV-only project
// or disable reporting without changing the client code.
val sentryDsn = providers.gradleProperty("BODHI_SENTRY_DSN")
    .orElse(providers.environmentVariable("BODHI_SENTRY_DSN"))
    .orElse("https://69210eb4f5b937ecc5b25f5f5abf2143@o4506537273393152.ingest.us.sentry.io/4512023646240768").get().trim()
val publicDsn = sentryDsn.takeIf {
    it.matches(Regex("""https://[A-Za-z0-9_-]+@[A-Za-z0-9.-]+(:[0-9]+)?(/[A-Za-z0-9_.-]+)+/?"""))
}.orEmpty()

android {
    namespace = "com.bodhiscan.tv"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.bodhiscan.tv"
        minSdk = 24
        targetSdk = 36
        versionCode = 6
        versionName = "1.5.2"
        buildConfigField("String", "SENTRY_DSN", "\"" + publicDsn + "\"")
    }

    signingConfigs {
        getByName("debug") {
            val rootKeystore = file("${rootDir}/debug.keystore")
            if (rootKeystore.exists()) {
                storeFile = rootKeystore
                storePassword = "android"
                keyAlias = "androiddebugkey"
                keyPassword = "android"
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        getByName("debug") {
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all {
            it.systemProperty("bodhiscan.test", "true")
            it.testLogging.exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
        }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.core)
    implementation(libs.coil.compose)
    implementation(libs.okhttp)
    implementation(libs.gson)
}

// Keep Media3 components on the same version for IMA/VMAP and TV player compatibility.
dependencies {
    implementation("androidx.media3:media3-exoplayer:1.9.0")
    implementation("androidx.media3:media3-ui:1.9.0")
    implementation("androidx.media3:media3-exoplayer-ima:1.9.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.18.1")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.5")
}
