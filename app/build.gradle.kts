import com.google.gms.googleservices.GoogleServicesPlugin.MissingGoogleServicesStrategy
import java.io.FileInputStream
import java.util.Properties

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.google.devtools.ksp)
  alias(libs.plugins.secrets)
  alias(libs.plugins.google.services)
  alias(libs.plugins.hilt.android)
  id("jacoco")
}

val appVersionCode: Int = providers.gradleProperty("APP_VERSION_CODE").map(String::toInt).get()
val appVersionName: String = providers.gradleProperty("APP_VERSION_NAME").get()

base {
  archivesName = "caudal-v$appVersionName"
}

android {
  namespace = "com.caudal.emmanuelmx"
  compileSdk { version = release(37) { minorApiLevel = 0 } }

  defaultConfig {
    applicationId = "com.caudal.emmanuelmx"
    minSdk = 24
    targetSdk = 37
    versionCode = appVersionCode
    versionName = appVersionName

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
  }

  signingConfigs {
    // Release: lee credenciales desde keystore.properties (local, en .gitignore)
    create("release") {
      val keystorePropertiesFile = rootProject.file("keystore.properties")
      if (keystorePropertiesFile.exists()) {
        val props = Properties().apply {
          load(FileInputStream(keystorePropertiesFile))
        }
        storeFile = file(props.getProperty("storeFile"))
        storePassword = props.getProperty("storePassword")
        keyAlias = props.getProperty("keyAlias")
        keyPassword = props.getProperty("keyPassword")
      } else {
        // Fallback: variables de entorno (para CI) o rutas por defecto
        val keystorePath = System.getenv("KEYSTORE_PATH") ?: "${rootDir}/caudal-release.keystore"
        storeFile = file(keystorePath)
        storePassword = System.getenv("STORE_PASSWORD") ?: ""
        keyAlias = System.getenv("KEY_ALIAS") ?: "caudal"
        keyPassword = System.getenv("KEY_PASSWORD") ?: ""
      }
    }
    // Debug: NO personalizar. Android usa automáticamente ~/.android/debug.keystore
  }

  buildTypes {
    release {
      isCrunchPngs = false
      isMinifyEnabled = true
      isShrinkResources = true
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      signingConfig = signingConfigs.getByName("release")
    }
    debug {
      // Debug usa el keystore por defecto de Android (NO especificar signingConfig)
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

  // Fase 4 / Tarea 4.1 — APK size: ship only the locales the app actually
  // supports (es base + en + pt). AndroidX/Firebase bundles ship ~85 locales;
  // this strips every other one from the release artifact.
  androidResources {
    localeFilters += listOf("en", "es", "pt")
  }

  // Fase 4 / Tarea 4.1 — drop stray archive signatures and debug metadata that
  // R8/packaging would otherwise carry into the APK.
  packaging {
    resources {
      excludes += setOf(
        "/META-INF/{AL2.0,LGPL2.1}",
        "/META-INF/DEPENDENCIES",
        "/META-INF/versions/**"
      )
    }
  }

  testOptions { unitTests { isIncludeAndroidResources = true } }

  dependenciesInfo {
    includeInApk = false
    includeInBundle = true
  }
}

secrets {
  propertiesFileName = ".env"
  defaultPropertiesFileName = ".env.example"
  ignoreList.add("FIREBASE_APPCHECK_DEBUG_TOKEN")
}

// Room schema export: checked-in schemas enable automatic migrations and act as
// a migration-contract diff in code review (Fase 0 / Tarea 0.1).
ksp {
  arg("room.schemaLocation", "$projectDir/schemas")
}

googleServices { missingGoogleServicesStrategy = MissingGoogleServicesStrategy.WARN }

dependencies {
  implementation(platform(libs.androidx.compose.bom))
  implementation(platform(libs.firebase.bom))
  implementation(libs.androidx.activity.compose)
  implementation(libs.androidx.compose.material.icons.core)
  implementation(libs.androidx.compose.material.icons.extended)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.graphics)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.biometric)
  implementation(libs.androidx.datastore.preferences)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  implementation(libs.androidx.navigation.compose)
  implementation(libs.coil.compose)
  implementation(libs.firebase.firestore)
  implementation(libs.firebase.auth)
  implementation(libs.androidx.credentials)
  implementation(libs.androidx.credentials.play.services)
  implementation(libs.googleid)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.coroutines.core)
  implementation(libs.hilt.android)
  ksp(libs.hilt.android.compiler)
  implementation(libs.androidx.hilt.navigation.compose)
  // Offline-first local source of truth (Fase 0 / Task 0.1)
  implementation(libs.androidx.room.runtime)
  implementation(libs.androidx.room.ktx)
  ksp(libs.androidx.room.compiler)
  implementation(libs.androidx.work.runtime.ktx)
  implementation(libs.androidx.glance.appwidget)
  implementation(libs.androidx.glance.material3)
  implementation(libs.vico.compose.m3)
  implementation(libs.vico.core)
  implementation(libs.play.services.auth)
  implementation(libs.okhttp)

  testImplementation(libs.androidx.compose.ui.test.junit4)
  testImplementation(libs.androidx.core)
  testImplementation(libs.androidx.junit)
  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
  testImplementation(libs.robolectric)

  androidTestImplementation(platform(libs.androidx.compose.bom))
  androidTestImplementation(libs.androidx.compose.ui.test.junit4)
  androidTestImplementation(libs.androidx.espresso.core)
  androidTestImplementation(libs.androidx.junit)
  androidTestImplementation(libs.androidx.runner)

  debugImplementation(libs.androidx.compose.ui.test.manifest)
  debugImplementation(libs.androidx.compose.ui.tooling)
}

configurations.configureEach {
  resolutionStrategy.force("org.jetbrains.kotlin:kotlin-metadata-jvm:${libs.versions.kotlinMetadataJvm.get()}")
}

// JaCoCo coverage for pure domain logic & use cases (EPIC-002 Task 2.13)
val domainCoverageExcludes = listOf(
  "**/R.class",
  "**/R$*.class",
  "**/BuildConfig.*",
  "**/Manifest*.*",
  "**/*_Factory*",
  "**/*_MembersInjector*",
  "**/Hilt_*",
  "**/*_HiltModules*",
  "**/*\$DefaultImpls*"
)

val domainClassDirs = files(
  layout.buildDirectory.dir("intermediates/built_in_kotlinc/debug/compileDebugKotlin/classes/com/caudal/emmanuelmx/domain")
)
val jacocoExecData = layout.buildDirectory.file("jacoco/testDebugUnitTest.exec")

tasks.register<JacocoReport>("jacocoDomainReport") {
  dependsOn("testDebugUnitTest")
  group = "verification"
  description = "Generates JaCoCo XML/HTML coverage reports for domain/ and domain/usecases/."
  reports {
    xml.required.set(true)
    html.required.set(true)
  }
  classDirectories.setFrom(domainClassDirs.asFileTree.matching { exclude(domainCoverageExcludes) })
  sourceDirectories.setFrom(files("src/main/java"))
  executionData.setFrom(jacocoExecData)
}

tasks.register<JacocoCoverageVerification>("jacocoDomainCoverageVerification") {
  dependsOn("testDebugUnitTest")
  group = "verification"
  description = "Enforces >=80% line coverage across domain/ and domain/usecases/."
  classDirectories.setFrom(domainClassDirs.asFileTree.matching { exclude(domainCoverageExcludes) })
  sourceDirectories.setFrom(files("src/main/java"))
  executionData.setFrom(jacocoExecData)
  violationRules {
    rule {
      limit {
        counter = "LINE"
        value = "COVEREDRATIO"
        minimum = "0.80".toBigDecimal()
      }
    }
  }
}