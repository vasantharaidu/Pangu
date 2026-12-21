import com.google.gms.googleservices.GoogleServicesPlugin.MissingGoogleServicesStrategy
import java.io.File
import java.util.Base64
import java.util.Properties

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.google.devtools.ksp)
  alias(libs.plugins.secrets)
  alias(libs.plugins.google.services)
}

val panguVersion = Properties().apply {
  rootProject.file("version.properties").inputStream().use { load(it) }
}
val panguVersionCode = panguVersion.getProperty("VERSION_CODE").toInt()
val panguVersionName = panguVersion.getProperty("VERSION_NAME")

// Read only the Pangu-specific public configuration from .env. The file itself is gitignored;
// no secret values are printed or committed. Gradle properties and environment variables override it.
val panguEnvProperties = Properties().apply {
  rootProject.file(".env").takeIf { it.isFile }?.inputStream()?.use { load(it) }
}
fun panguConfigValue(name: String, fallback: String = ""): String {
  val values = sequenceOf(
    providers.gradleProperty(name).orNull,
    providers.environmentVariable(name).orNull,
    panguEnvProperties.getProperty(name)
  )
  return values.firstOrNull { !it.isNullOrBlank() } ?: fallback
}
fun buildConfigString(value: String): String =
  "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

val panguApiWorkerUrl = panguConfigValue("PANGU_API_WORKER_URL")
val panguTestApiWorkerUrl = panguConfigValue("PANGU_TEST_API_WORKER_URL")
val panguSupabaseUrl = panguConfigValue(
  "PANGU_SUPABASE_URL",
  "https://zeipzwpjvnkncbkijjdl.supabase.co"
)
val panguSupabasePublishableKey = panguConfigValue(
  "PANGU_SUPABASE_PUBLISHABLE_KEY",
  "sb_publishable_K_jNILXHvUDE4FkRzVygoQ_bnSXRIow"
)
val panguSupabaseRemindersEnabled =
  panguConfigValue("PANGU_SUPABASE_REMINDERS_ENABLED", "false").toBooleanStrictOrNull() ?: false


android {
  namespace = "com.example"
  compileSdk { version = release(36) { minorApiLevel = 1 } }

  defaultConfig {
    applicationId = "com.aistudio.pangu.kmxqvr"
    minSdk = 24
    targetSdk = 36
    versionCode = panguVersionCode
    versionName = panguVersionName
    manifestPlaceholders["appLabel"] = "Pangu $panguVersionName"
    buildConfigField("String", "PANGU_API_WORKER_URL", buildConfigString(panguApiWorkerUrl))
    buildConfigField("String", "PANGU_SUPABASE_URL", buildConfigString(panguSupabaseUrl))
    buildConfigField("String", "PANGU_SUPABASE_PUBLISHABLE_KEY", buildConfigString(panguSupabasePublishableKey))
    buildConfigField("String", "PANGU_SUPABASE_REMINDERS_ENABLED", buildConfigString(panguSupabaseRemindersEnabled.toString()))

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
  }

  // Do not remove or modify these signingConfigs. They are necessary for building, installing,
  // and updating Android apps in AI Studio.
  signingConfigs {
    create("release") {
      val keystorePath = System.getenv("KEYSTORE_PATH") ?: "${rootDir}/my-upload-key.jks"
      storeFile = file(keystorePath)
      storePassword = System.getenv("STORE_PASSWORD")
      keyAlias = "upload"
      keyPassword = System.getenv("KEY_PASSWORD")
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
      isMinifyEnabled = false
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      // Do not remove or modify this signingConfig assignment. It is necessary for Android apps in
      // AI Studio.
      signingConfig = signingConfigs.getByName("release")
    }
    debug {
      // Do not remove or modify this signingConfig assignment. It is necessary for Android apps in
      // AI Studio.
      signingConfig = signingConfigs.getByName("debugConfig")
    }
    create("isolatedTest") {
      initWith(getByName("debug"))
      applicationIdSuffix = ".test"
      versionNameSuffix = "-test"
      manifestPlaceholders["appLabel"] = "Pangu TEST $panguVersionName"
      signingConfig = signingConfigs.getByName("debugConfig")
      buildConfigField("String", "PANGU_API_WORKER_URL", buildConfigString(panguTestApiWorkerUrl))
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
  dependenciesInfo {
    includeInApk = false
    includeInBundle = true
  }
}

// Configure the Secrets Gradle Plugin to use .env and .env.example files
// to match the convention used in Web projects.
secrets {
  propertiesFileName = ".env"
  defaultPropertiesFileName = ".env.example"
  ignoreList.add("FIREBASE_APPCHECK_DEBUG_TOKEN")
}

googleServices { missingGoogleServicesStrategy = MissingGoogleServicesStrategy.WARN }

// Some unused dependencies are commented out below instead of being removed.
// This makes it easy to add them back in the future if needed.
dependencies {
  implementation(platform(libs.androidx.compose.bom))
  implementation(platform(libs.firebase.bom))
  // implementation(libs.accompanist.permissions)
  implementation(libs.androidx.activity.compose)
  // implementation(libs.androidx.camera.camera2)
  // implementation(libs.androidx.camera.core)
  // implementation(libs.androidx.camera.lifecycle)
  // implementation(libs.androidx.camera.view)
  implementation(libs.androidx.compose.material.icons.core)
  implementation(libs.androidx.compose.material.icons.extended)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.graphics)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.datastore.preferences)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  // implementation(libs.androidx.navigation.compose)
  // implementation(libs.androidx.room.ktx)
  // implementation(libs.androidx.room.runtime)
  // implementation(libs.coil.compose)
  // implementation(libs.converter.moshi)
  // implementation(libs.firebase.ai)
  implementation(libs.firebase.firestore)
  implementation(libs.firebase.auth)
  implementation(libs.firebase.functions)
  implementation("com.google.firebase:firebase-messaging")
  implementation(libs.androidx.credentials)
  implementation(libs.androidx.credentials.play.services)
  implementation(libs.googleid)
  implementation(libs.androidx.work.runtime.ktx)
  implementation(libs.play.app.update)
  implementation(libs.play.app.update.ktx)
  // implementation(libs.firebase.appcheck.recaptcha)
  // implementation(libs.firebase.appcheck.debug)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.coroutines.core)
  // implementation(libs.logging.interceptor)
  // implementation(libs.moshi.kotlin)
  // implementation(libs.okhttp)
  // implementation(libs.play.services.location)
  // implementation(libs.retrofit)
  testImplementation(libs.androidx.compose.ui.test.junit4)
  testImplementation(libs.androidx.core)
  testImplementation(libs.androidx.junit)
  testImplementation(libs.junit)
  testImplementation(libs.mockito.core)
  testImplementation(libs.kotlinx.coroutines.test)
  testImplementation(libs.robolectric)
  androidTestImplementation(platform(libs.androidx.compose.bom))
  androidTestImplementation(libs.androidx.compose.ui.test.junit4)
  androidTestImplementation(libs.androidx.espresso.core)
  androidTestImplementation(libs.androidx.junit)
  androidTestImplementation(libs.androidx.runner)
  debugImplementation(libs.androidx.compose.ui.test.manifest)
  debugImplementation(libs.androidx.compose.ui.tooling)
  // "ksp"(libs.androidx.room.compiler)
  // "ksp"(libs.moshi.kotlin.codegen)
}

// Automatically materialize debug.keystore from debug.keystore.base64 on fresh clones / GitHub CI
// where gitignored debug.keystore is absent, or generate a standard debug keystore via keytool if
// debug.keystore.base64 was omitted during export. Never modifies existing keystores.
val ensureDebugKeystore =
  tasks.register("ensureDebugKeystore") {
    val keystoreFile = rootProject.layout.projectDirectory.file("debug.keystore").asFile
    val base64File = rootProject.layout.projectDirectory.file("debug.keystore.base64").asFile
    onlyIf { !keystoreFile.exists() }
    doLast {
      if (base64File.exists()) {
        val encoded = base64File.readText().replace(Regex("\\s+"), "")
        keystoreFile.writeBytes(Base64.getDecoder().decode(encoded))
      } else {
        val keytoolPath =
          File(System.getProperty("java.home"), "bin/keytool")
            .takeIf { it.exists() }
            ?.absolutePath ?: "keytool"
        val process =
          ProcessBuilder(
              keytoolPath,
              "-genkeypair",
              "-v",
              "-keystore",
              keystoreFile.absolutePath,
              "-storepass",
              "android",
              "-alias",
              "androiddebugkey",
              "-keypass",
              "android",
              "-keyalg",
              "RSA",
              "-keysize",
              "2048",
              "-validity",
              "10000",
              "-dname",
              "CN=Android Debug,O=Android,C=US",
            )
            .redirectErrorStream(true)
            .start()
        val output = process.inputStream.bufferedReader().readText()
        if (process.waitFor() != 0) {
          throw IllegalStateException("Failed to generate debug.keystore via keytool:\n$output")
        }
      }
    }
  }

tasks
  .matching { it.name == "validateSigningDebug" || it.name == "packageDebug" }
  .configureEach { dependsOn(ensureDebugKeystore) }


// Never allow the isolated-test variant to fall back to the production Firebase config.
// Its config is local-only at app/src/isolatedTest/google-services.json.
tasks.matching { it.name == "processIsolatedTestGoogleServices" }.configureEach {
  doFirst {
    val isolatedConfig = project.file("src/isolatedTest/google-services.json")
    require(isolatedConfig.isFile) {
      "Missing app/src/isolatedTest/google-services.json. Register com.aistudio.pangu.kmxqvr.test in Firebase project pangu-isolated-test; refusing to build a test APK with production Firebase settings."
    }
    val config = groovy.json.JsonSlurper().parse(isolatedConfig) as Map<*, *>
    val projectId = (config["project_info"] as? Map<*, *>)?.get("project_id")
    require(projectId == "pangu-isolated-test") {
      "Isolated test google-services.json must belong to Firebase project pangu-isolated-test; refusing to build."
    }
    val clients = config["client"] as? List<*> ?: emptyList<Any>()
    val hasTestPackage = clients.any { client ->
      val info = (client as? Map<*, *>)?.get("client_info") as? Map<*, *>
      val android = info?.get("android_client_info") as? Map<*, *>
      android?.get("package_name") == "com.aistudio.pangu.kmxqvr.test"
    }
    require(hasTestPackage) {
      "Isolated test google-services.json must contain Android package com.aistudio.pangu.kmxqvr.test."
    }
  }
}
