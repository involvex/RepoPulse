plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.google.devtools.ksp)
  alias(libs.plugins.kotlin.serialization)
}

// UTP configs and Robolectric unit-test classpaths resolve outside the plugin classpath.
apply(from = rootProject.file("gradle/dependabot-overrides.gradle.kts"))

android {
  namespace = "dev.involvex"
  compileSdk { version = release(37) { minorApiLevel = 1 } }

  defaultConfig {
    applicationId = "dev.involvex.repopulse"
    minSdk = 24
    targetSdk = 37
    versionCode = System.getenv("VERSION_CODE")?.toIntOrNull() ?: 10100
    versionName = System.getenv("VERSION_NAME") ?: "1.1.0"

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
  }

  // Release signing is opt-in via environment variables so local and CI builds
  // without secrets keep working. The release workflow decodes
  // ANDROID_KEYSTORE_BASE64 and passes KEYSTORE_PATH plus the password/alias
  // variables below; ANDROID_* names are accepted as aliases.
  signingConfigs {
    create("release") {
      val keystorePath = System.getenv("KEYSTORE_PATH") ?: System.getenv("ANDROID_KEYSTORE_PATH")
      val storePasswordValue =
        System.getenv("STORE_PASSWORD") ?: System.getenv("ANDROID_KEYSTORE_PASSWORD")
      val keyAliasValue =
        (System.getenv("KEY_ALIAS") ?: System.getenv("ANDROID_KEY_ALIAS"))
          ?.takeIf { it.isNotBlank() } ?: "upload"
      val keyPasswordValue =
        System.getenv("KEY_PASSWORD") ?: System.getenv("ANDROID_KEY_PASSWORD")
      if (
        !keystorePath.isNullOrBlank() && file(keystorePath).exists() &&
        !storePasswordValue.isNullOrBlank() && !keyPasswordValue.isNullOrBlank()
      ) {
        storeFile = file(keystorePath)
        storePassword = storePasswordValue
        keyAlias = keyAliasValue
        keyPassword = keyPasswordValue
      }
    }
    create("debugConfig") {
      storeFile = file("${rootDir}/debug.keystore")
      storePassword = "android"
      keyAlias = "androiddebugkey"
      keyPassword = "android"
    }
  }

  buildTypes {
    release {
      isCrunchPngs = false
      isMinifyEnabled = true
      isShrinkResources = true
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      // Unsigned when no release keystore is configured (local/CI without secrets);
      // signed when the release workflow provides the keystore and passwords.
      val releaseSigning = signingConfigs.getByName("release")
      signingConfig = if (releaseSigning.storeFile != null) releaseSigning else null
    }
    debug {
      signingConfig = signingConfigs.getByName("debugConfig")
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
  testOptions { unitTests { isIncludeAndroidResources = true } }
  sourceSets {
    getByName("debug") {
      assets.srcDir(file("$buildDir/generated/roomDebugAssets"))
    }
  }
  dependenciesInfo {
    includeInApk = false
    includeInBundle = true
  }
}

dependencies {
  implementation(platform(libs.androidx.compose.bom))
  implementation(libs.androidx.activity.compose)
  implementation(libs.androidx.compose.material.icons.core)
  implementation(libs.androidx.compose.material.icons.extended)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.material3.windowsizeclass)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.graphics)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.datastore.preferences)
  implementation(libs.androidx.glance.appwidget)
  implementation(libs.androidx.glance.material3)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  implementation(libs.androidx.navigation.compose)
  implementation(libs.androidx.room.ktx)
  implementation(libs.androidx.room.runtime)
  implementation(libs.androidx.work.runtime.ktx)
  implementation(libs.converter.moshi)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.coroutines.core)
  implementation(libs.kotlinx.serialization.json)
  implementation(libs.moshi.kotlin)
  implementation(libs.okhttp)
  implementation(libs.retrofit)
  testImplementation(libs.androidx.compose.ui.test.junit4)
  testImplementation(libs.androidx.core)
  testImplementation(libs.androidx.junit)
  testImplementation(libs.androidx.room.testing)
  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
  testImplementation(libs.mockwebserver)
  testImplementation(libs.robolectric)
  androidTestImplementation(platform(libs.androidx.compose.bom))
  androidTestImplementation(libs.androidx.compose.ui.test.junit4)
  androidTestImplementation(libs.androidx.espresso.core)
  androidTestImplementation(libs.androidx.junit)
  androidTestImplementation(libs.androidx.runner)
  debugImplementation(libs.androidx.compose.ui.test.manifest)
  debugImplementation(libs.androidx.compose.ui.tooling)
  "ksp"(libs.androidx.room.compiler)
  "ksp"(libs.moshi.kotlin.codegen)
}

ksp {
  arg("room.schemaLocation", "$projectDir/schemas")
}

val prepareRoomDebugAssets by tasks.registering(Copy::class) {
  from(layout.projectDirectory.dir("schemas"))
  into(layout.buildDirectory.dir("generated/roomDebugAssets"))
}

tasks.configureEach {
  if (name != "prepareRoomDebugAssets" && name.contains("Debug") &&
    (name.contains("Assets") || name.contains("UnitTest") || name.contains("lint", ignoreCase = true))
  ) {
    dependsOn(prepareRoomDebugAssets)
  }
}
