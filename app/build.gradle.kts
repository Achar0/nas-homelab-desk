plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.compose.compiler)
}

// DESK_VERSION_CODE: only to test an update over USB (install an older number, let it update itself)
val commitCount = System.getenv("DESK_VERSION_CODE")?.toInt()
  ?: providers.exec { commandLine("git", "rev-list", "--count", "HEAD") }.standardOutput.asText.get().trim().toInt()

android {
  namespace = "it.achar0.desk"
  compileSdk { version = release(37) { minorApiLevel = 2 } }   // only what the libraries are compiled against
  defaultConfig {
    applicationId = "it.achar0.desk"
    minSdk = 34
    targetSdk = 36
    // OTA: the version is the commit count, so the laptop and CI give the same number for the same commit
    versionCode = commitCount
    versionName = "v$commitCount"
    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    manifestPlaceholders["cleartext"] = "false"
  }

  // OTA: every APK must carry the same key, or the phone refuses the update. It is the laptop's debug keystore
  // (~/.android/debug.keystore); to publish, CI gets the same file from the DEBUG_KEYSTORE_B64 secret through
  // DESK_KEYSTORE. Without either, Android makes a key of its own: enough to test, useless on the phone.
  signingConfigs {
    getByName("debug") {
      System.getenv("DESK_KEYSTORE")?.let { storeFile = file(it) }
    }
  }

  buildTypes {
    // OTA: optimised (a tenth of the debug APK, and Compose runs much faster), signed with the same key
    release {
      isMinifyEnabled = true
      isShrinkResources = true
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      signingConfig = signingConfigs.getByName("debug")
    }
    // The release, but its Home and its GitHub are the ones tools/virtual_phone.py plays, without HTTPS
    create("virtualPhone") {
      initWith(getByName("release"))
      matchingFallbacks += listOf("release")
      manifestPlaceholders["cleartext"] = "true"
    }
    // Screenshot tests only: the Compose test activity must not go in the other APKs
    create("screens") {
      initWith(getByName("debug"))
      matchingFallbacks += listOf("debug")
    }
  }
  testBuildType = "screens"
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }
  buildFeatures {
    compose = true
    aidl = false
    buildConfig = false
    shaders = false
  }

  packaging {
    resources {
      excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
  }
}

kotlin {
  jvmToolchain(17)
}

dependencies {
  val composeBom = platform(libs.androidx.compose.bom)
  implementation(composeBom)
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.activity.compose)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.material3)
  testImplementation(libs.junit)
  testImplementation(libs.json)   // the real org.json for JVM tests (android.jar only has stubs)
  androidTestImplementation(composeBom)
  androidTestImplementation(libs.androidx.compose.ui.test.junit4)
  androidTestImplementation(libs.androidx.test.ext.junit)
  androidTestImplementation(libs.androidx.test.runner)
  add("screensImplementation", libs.androidx.compose.ui.test.manifest)
}
