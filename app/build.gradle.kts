import com.android.build.gradle.internal.api.BaseVariantOutputImpl
import java.util.Properties

val keystoreProperties = Properties()
val keystorePropertiesFile = rootProject.file("keystore.properties")
val hasReleaseSigningProperties = if (keystorePropertiesFile.isFile) {
    keystorePropertiesFile.inputStream().use(keystoreProperties::load)
    val requiredKeys = listOf("storeFile", "storePassword", "keyAlias", "keyPassword")
    val missingKeys = requiredKeys.filter { keystoreProperties.getProperty(it).isNullOrBlank() }
    if (missingKeys.isNotEmpty()) {
        throw GradleException(
            "keystore.properties is missing required signing properties: ${missingKeys.joinToString()}"
        )
    }
    true
} else {
    logger.warn("keystore.properties was not found; the release build will be unsigned.")
    false
}

fun googleWebClientIdFromServices(): String {
    val servicesFile = rootProject.file("app/google-services.json")
    if (!servicesFile.isFile) return ""
    val root = groovy.json.JsonSlurper().parse(servicesFile) as? Map<*, *> ?: return ""
    val clients = root["client"] as? List<*> ?: return ""
    val matchingClient = clients.firstOrNull { value ->
        val client = value as? Map<*, *> ?: return@firstOrNull false
        val clientInfo = client["client_info"] as? Map<*, *> ?: return@firstOrNull false
        val androidInfo = clientInfo["android_client_info"] as? Map<*, *> ?: return@firstOrNull false
        androidInfo["package_name"] == "com.sportmatch"
    } as? Map<*, *> ?: return ""
    val oauthClients = matchingClient["oauth_client"] as? List<*> ?: return ""
    return oauthClients.firstNotNullOfOrNull { value ->
        val oauthClient = value as? Map<*, *> ?: return@firstNotNullOfOrNull null
        if (oauthClient["client_type"].toString() == "3") {
            oauthClient["client_id"] as? String
        } else {
            null
        }
    }.orEmpty()
}

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("kotlin-kapt")
    id("com.google.dagger.hilt.android")
    id("com.google.gms.google-services")
    id("org.jetbrains.kotlin.plugin.serialization") version "1.9.22"
}

android {
    namespace = "com.sportmatch"
    compileSdk = 34

    signingConfigs {
        create("release") {
            if (hasReleaseSigningProperties) {
                storeFile = rootProject.file(keystoreProperties.getProperty("storeFile").trim())
                storePassword = keystoreProperties.getProperty("storePassword")
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
            }
        }
    }

    defaultConfig {
        applicationId = "com.sportmatch"
        minSdk = 24
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"

        ndk {
            abiFilters += "arm64-v8a"
        }

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        val localProperties = Properties()
        rootProject.file("local.properties").inputStream().use { localProperties.load(it) }
        val configuredGoogleClientId = localProperties.getProperty("GOOGLE_WEB_CLIENT_ID")
            ?.trim()
            ?.takeIf { it.isNotBlank() && !it.contains("YOUR_", ignoreCase = true) }
            ?: googleWebClientIdFromServices()
        buildConfigField("String", "SUPABASE_URL", "\"${localProperties.getProperty("SUPABASE_URL", "https://YOUR_PROJECT.supabase.co")}\"")
        buildConfigField("String", "SUPABASE_ANON_KEY", "\"${localProperties.getProperty("SUPABASE_ANON_KEY", "YOUR_ANON_KEY")}\"")
        buildConfigField("String", "GOOGLE_WEB_CLIENT_ID", "\"$configuredGoogleClientId\"")
        buildConfigField(
            "String",
            "CHAMPIONSHIP_NOTIFICATION_ENDPOINT",
            "\"${localProperties.getProperty("CHAMPIONSHIP_NOTIFICATION_ENDPOINT", "")}\""
        )
    }

    buildTypes {
        release {
            if (hasReleaseSigningProperties) {
                signingConfig = signingConfigs.getByName("release")
            }
            isMinifyEnabled = false
            isShrinkResources = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }

    kotlinOptions {
        jvmTarget = "1.8"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    composeOptions {
        kotlinCompilerExtensionVersion = "1.5.8"
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

android.applicationVariants.configureEach {
    if (buildType.name == "release") {
        outputs.forEach { output ->
            (output as? BaseVariantOutputImpl)?.outputFileName = "SportMatch.apk"
        }
    }
}

dependencies {
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.0.4")

    // AndroidX Core
    implementation("androidx.core:core-ktx:1.12.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.7.0")
    implementation("androidx.activity:activity-compose:1.8.2")

    // Compose
    implementation("androidx.compose.ui:ui:1.6.4")
    implementation("androidx.compose.ui:ui-tooling-preview:1.6.4")
    implementation("androidx.compose.material3:material3:1.2.0")
    implementation("androidx.compose.material:material-icons-extended:1.6.4")

    // Navigation Compose
    implementation("androidx.navigation:navigation-compose:2.7.7")

    // Hilt DI
    implementation("com.google.dagger:hilt-android:2.51.1")
    implementation("androidx.hilt:hilt-navigation-compose:1.1.0")
    implementation("androidx.hilt:hilt-work:1.1.0")
    implementation("androidx.work:work-runtime-ktx:2.9.0")
    kapt("com.google.dagger:hilt-compiler:2.51.1")

    // Room
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    kapt("androidx.room:room-compiler:2.6.1")

    // Coroutines
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.7.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.7.3")

    // Supabase
    implementation("io.github.jan-tennert.supabase:gotrue-kt:2.2.0")
    implementation("io.github.jan-tennert.supabase:postgrest-kt:2.2.0")
    implementation("io.github.jan-tennert.supabase:realtime-kt:2.2.0")
    implementation("io.github.jan-tennert.supabase:storage-kt:2.2.0")
    implementation("io.ktor:ktor-client-android:2.3.8")

    // Firebase Messaging
    implementation("com.google.firebase:firebase-messaging:23.3.0")

    // Coil for image loading
    implementation("io.coil-kt:coil-compose:2.6.0")

    // Serialization
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.6.3")

    // Google Sign-In
    implementation("com.google.android.gms:play-services-auth:21.0.0")
    
    // Test
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test.ext:junit:1.1.5")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.5.1")
    androidTestImplementation("androidx.compose.ui:ui-test-junit4:1.6.4")
    debugImplementation("androidx.compose.ui:ui-tooling:1.6.4")
    debugImplementation("androidx.compose.ui:ui-test-manifest:1.6.4")
}