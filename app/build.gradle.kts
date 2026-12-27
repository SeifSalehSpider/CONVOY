import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// ---------------------------------------------------------------------------
// Optional local-secret files (never committed — see .gitignore / README.md)
// ---------------------------------------------------------------------------
val firebaseConfigFile = file("google-services.json")
val hasFirebaseConfig = firebaseConfigFile.exists()

val facebookProps = Properties().apply {
    val f = rootProject.file("facebook.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
val facebookAppId: String = (facebookProps.getProperty("facebookAppId")
    ?: providers.gradleProperty("facebookAppId").orNull ?: "").trim()
val facebookClientToken: String = (facebookProps.getProperty("facebookClientToken")
    ?: providers.gradleProperty("facebookClientToken").orNull ?: "").trim()
val facebookConfigured = facebookAppId.isNotBlank() && facebookClientToken.isNotBlank()
val convoyOsrmBaseUrl = (
    providers.gradleProperty("convoyOsrmBaseUrl").orNull
        ?: "https://router.project-osrm.org/"
    ).trim().let { url -> if (url.endsWith("/")) url else "$url/" }
// Map tile provider: "esri" (Dark Gray Canvas, default dark theme) or "osm" (Mapnik).
val convoyTileSource = (
    providers.gradleProperty("convoyTileSource").orNull ?: "esri"
    ).trim().lowercase().also { source ->
    require(source == "esri" || source == "osm") {
        "convoyTileSource must be 'esri' or 'osm' (got '$source')"
    }
}

val keystorePropsFile = rootProject.file("keystore.properties")
val keystoreProps = Properties().apply {
    if (keystorePropsFile.exists()) keystorePropsFile.inputStream().use { load(it) }
}

// Firebase / Crashlytics are only wired in when a real google-services.json is
// present. Without it the app runs in "local mode" (guest profile persisted on
// device) so any developer can clone and build the project with no secrets.
if (hasFirebaseConfig) {
    apply(plugin = "com.google.gms.google-services")
    apply(plugin = "com.google.firebase.crashlytics")
}

android {
    namespace = "com.example.convoy"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    defaultConfig {
        applicationId = "com.example.convoy"
        minSdk = 30
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        manifestPlaceholders["facebookAppId"] = facebookAppId
        manifestPlaceholders["facebookClientToken"] = facebookClientToken

        buildConfigField("String", "FACEBOOK_APP_ID", "\"$facebookAppId\"")
        buildConfigField("boolean", "FACEBOOK_CONFIGURED", facebookConfigured.toString())
        buildConfigField("String", "OSRM_BASE_URL", "\"$convoyOsrmBaseUrl\"")
        buildConfigField("String", "MAP_TILE_SOURCE", "\"$convoyTileSource\"")
    }

    buildTypes {
        debug {
            versionNameSuffix = "-debug"
            buildConfigField("String", "ENV", "\"debug\"")
            buildConfigField("boolean", "CRASH_REPORTING_ENABLED", "false")
            buildConfigField("boolean", "FIREBASE_CONFIGURED", hasFirebaseConfig.toString())
        }
        release {
            buildConfigField("String", "ENV", "\"release\"")
            buildConfigField("boolean", "CRASH_REPORTING_ENABLED", "true")
            buildConfigField("boolean", "FIREBASE_CONFIGURED", hasFirebaseConfig.toString())

            optimization {
                enable = true
                packageScope = setOf("androidx.**", "kotlin.**", "kotlinx.**")
            }

            // Release signing is read from the git-ignored keystore.properties.
            // If it is missing, Gradle still produces an unsigned release APK.
            if (keystorePropsFile.exists()) {
                val requiredKeystoreKeys = listOf(
                    "storeFile",
                    "storePassword",
                    "keyAlias",
                    "keyPassword",
                )
                val missingKeystoreKeys = requiredKeystoreKeys.filter { key ->
                    keystoreProps.getProperty(key).isNullOrBlank()
                }
                require(missingKeystoreKeys.isEmpty()) {
                    "keystore.properties is missing: ${missingKeystoreKeys.joinToString()}"
                }
                signingConfig = signingConfigs.create("release") {
                    storeFile = rootProject.file(keystoreProps.getProperty("storeFile"))
                    storePassword = keystoreProps.getProperty("storePassword")
                    keyAlias = keystoreProps.getProperty("keyAlias")
                    keyPassword = keystoreProps.getProperty("keyPassword")
                }
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.navigation.compose)
    // Force a modern Fragment version: firebase-auth still declares fragment 1.1.0, which
    // trips lintVitalRelease (InvalidFragmentVersionForActivityResult).
    implementation(libs.androidx.fragment.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)

    // Firebase (requires google-services.json to be active at runtime)
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.auth)
    implementation(libs.firebase.database)
    implementation(libs.firebase.messaging)
    implementation(libs.firebase.crashlytics)

    // Facebook Login (requires facebook.properties + Firebase Facebook provider)
    implementation(libs.facebook.login)

    // Location & Maps
    implementation(libs.play.services.location)
    implementation(libs.osmdroid.android)

    // Networking & OSRM
    implementation(libs.retrofit)
    implementation(libs.retrofit.converter.gson)
    implementation(libs.okhttp)
    implementation(libs.okhttp.logging)

    // Coroutines
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.junit)
    testImplementation(libs.org.json)
    testImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.test.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
