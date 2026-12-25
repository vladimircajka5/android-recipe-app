import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
}

if (file("google-services.json").exists()) {
    apply(plugin = "com.google.gms.google-services")
}

val localSettings = Properties()
val localSettingsFile = rootProject.file("local.properties")
if (localSettingsFile.isFile) {
    localSettingsFile.inputStream().use { localSettings.load(it) }
}

fun localString(name: String): String {
    val value = localSettings.getProperty(name, "").trim()
    require(value.matches(Regex("[a-zA-Z0-9._:/-]*"))) { "Invalid local setting: $name" }
    return buildString {
        append(34.toChar())
        append(value)
        append(34.toChar())
    }
}

android {
    buildFeatures {
        buildConfig = true
    }

    namespace = "com.siit.recipeapp"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.siit.recipeapp"
        minSdk = 34
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"
        buildConfigField("String", "SUPABASE_URL", localString("supabase.url"))
        buildConfigField("String", "SUPABASE_PUBLISHABLE_KEY", localString("supabase.publishableKey"))

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            optimization {
                enable = true
                packageScope = setOf("androidx.**", "kotlin.**", "kotlinx.**")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

dependencies {
    implementation(libs.activity.ktx)
    implementation(libs.camera.core)
    implementation(libs.camera.camera2)
    implementation(libs.camera.lifecycle)
    implementation(libs.camera.view)
    implementation(libs.mlkit.barcode)
    implementation(libs.appcompat)
    implementation(libs.constraintlayout)
    implementation(libs.material)
    testImplementation(libs.junit)
    androidTestImplementation(libs.espresso.core)
    androidTestImplementation(libs.ext.junit)
    implementation(libs.drawerlayout)

    // Firebase BoM
    implementation(platform(libs.firebase.bom))

    // Firebase services
    implementation(libs.firebase.auth)
    implementation(libs.firebase.firestore)
    //implementation(libs.firebase.storage)

    // Room (for local data and offline mode)
    implementation(libs.room.runtime)
    annotationProcessor(libs.room.compiler)

    // Ucitavanje slika sa URL-a
    implementation(libs.glide)

    // OpenStreetMap
    implementation(libs.osmdroid.android)
}