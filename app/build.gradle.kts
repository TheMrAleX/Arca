import java.security.MessageDigest
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

// Firma de release: si existe keystore.properties en la raíz se usa; si no, la clave de debug
// (vale para instalar en tu móvil, no para publicar). Ver COMPILAR.md.
val keystoreProps = rootProject.file("keystore.properties").takeIf { it.exists() }
    ?.let { f -> Properties().apply { f.inputStream().use { load(it) } } }

// Clave de TMDB incluida (opcional): variable de entorno TMDB_KEY (CI) o tmdb.key en
// local.properties. Va enmascarada para que no salga en claro en el APK. Es un estorbo, no
// un secreto: quien descompile la app puede recuperarla.
val tmdbKey = providers.environmentVariable("TMDB_KEY").orNull?.takeIf { it.isNotBlank() }
    ?: rootProject.file("local.properties").takeIf { it.exists() }
        ?.let { f -> Properties().apply { f.inputStream().use { load(it) } }.getProperty("tmdb.key") }
    ?: ""
// La misma máscara que en BuiltInKey.kt.
val tmdbMask = MessageDigest.getInstance("SHA-256").digest("arca:tmdb".toByteArray())
val tmdbPacked = tmdbKey.trim().toByteArray()
    .mapIndexed { i, b -> (b.toInt() xor tmdbMask[i % tmdbMask.size].toInt()).toByte() }
    .joinToString(",", "new byte[]{", "}")

// Equivalente a `flutter build apk --split-per-abi`: ./gradlew assembleRelease -PsplitPerAbi
val splitPerAbi = providers.gradleProperty("splitPerAbi").isPresent

// La versión de una release sale de la etiqueta de Git (CI pasa -PversionName=X.Y.Z).
val appVersion = providers.gradleProperty("versionName").getOrElse("0.2.0")
val appVersionCode = providers.gradleProperty("versionName").map { v ->
    val (major, minor, patch) = v.split(".").map(String::toInt)
    major * 10_000 + minor * 100 + patch
}.getOrElse(1)
val updateRepo = providers.gradleProperty("updateRepo").getOrElse("TheMrAleX/Arca")

android {
    namespace = "com.themralex.arca"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.themralex.arca"
        minSdk = 26
        targetSdk = 36
        versionCode = appVersionCode
        versionName = appVersion
        buildConfigField("byte[]", "TMDB_KEY", tmdbPacked)
        buildConfigField("String", "UPDATE_REPO", "\"$updateRepo\"")
    }

    signingConfigs {
        if (keystoreProps != null) {
            create("release") {
                storeFile = rootProject.file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName(if (keystoreProps != null) "release" else "debug")
        }
    }

    splits {
        abi {
            isEnable = splitPerAbi
            reset()
            include("arm64-v8a", "armeabi-v7a")
            isUniversalApk = true
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
}


ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(libs.androidx.core)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.process)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.splash)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.compose.ui.tooling.preview)
    debugImplementation(libs.compose.ui.tooling)

    implementation(libs.media3.exoplayer)
    implementation(libs.media3.ui)
    implementation(libs.media3.session)
    implementation(libs.media3.ffmpeg)

    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)

    implementation(libs.datastore.preferences)
    implementation(libs.coil.compose)
    implementation(libs.haze)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.coroutines.guava)

    testImplementation(libs.junit)
}
