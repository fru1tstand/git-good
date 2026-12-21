import java.time.Duration
import java.util.Properties
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.tasks.KotlinJvmCompile

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.kotlin.serialization)
  alias(libs.plugins.ksp)
  alias(libs.plugins.hilt)
}

val devGeminiKey: String = run {
  val secretsFile = rootProject.file("secrets.properties")
  if (!secretsFile.isFile) "" else {
    val props = Properties()
    secretsFile.inputStream().use { props.load(it) }
    props.getProperty("GEMINI_DEV_API_KEY")?.trim().orEmpty()
  }
}

android {
  namespace = "me.fru1t.gitgood"
  compileSdk {
    version = release(36) {
      minorApiLevel = 1
    }
  }

  defaultConfig {
    applicationId = "me.fru1t.gitgood"
    minSdk = 28
    targetSdk = 36
    versionCode = 1
    versionName = "1.0"

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
  }

  buildFeatures {
    compose = true
    buildConfig = true
  }

  buildTypes {
    debug {
      val escaped = devGeminiKey.replace("\\", "\\\\").replace("\"", "\\\"")
      buildConfigField("String", "GEMINI_DEV_API_KEY", "\"$escaped\"")
    }
    release {
      // Security invariant: release builds MUST NEVER embed developer keys from secrets.properties
      buildConfigField("String", "GEMINI_DEV_API_KEY", "\"\"")
      optimization {
        enable = false
      }
    }
  }

  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
  }

  testOptions {
    unitTests {
      isIncludeAndroidResources = true
      isReturnDefaultValues = true
    }
  }
}

tasks.withType<KotlinJvmCompile>().configureEach {
  compilerOptions {
    jvmTarget.set(JvmTarget.JVM_11)
  }
}

tasks.withType<Test>().configureEach {
  timeout.set(Duration.ofMinutes(3))
  if (devGeminiKey.isNotEmpty()) {
    systemProperty("GEMINI_DEV_API_KEY", devGeminiKey)
  }
}

dependencies {
  implementation(project(":core:model"))
  implementation(project(":core:contracts"))
  implementation(project(":core:ui-common"))
  implementation(project(":core:database"))
  implementation(project(":core:prefs"))
  implementation(project(":core:domain"))

  implementation(project(":engine:capacity"))
  implementation(project(":engine:prediction"))
  implementation(project(":engine:calibration"))
  implementation(project(":engine:xp"))

  implementation(project(":infra:timer"))
  implementation(project(":infra:gemini"))
  implementation(project(":infra:portability"))
  implementation(project(":infra:fitnotes"))

  implementation(project(":feature:today"))
  implementation(project(":feature:workout"))
  implementation(project(":feature:debrief"))
  implementation(project(":feature:branches"))
  implementation(project(":feature:datalab"))
  implementation(project(":feature:history"))
  implementation(project(":feature:character"))
  implementation(project(":feature:library"))
  implementation(project(":feature:settings"))

  val composeBom = platform(libs.androidx.compose.bom)
  implementation(composeBom)
  testImplementation(composeBom)
  debugImplementation(composeBom)

  implementation(libs.androidx.appcompat)
  implementation(libs.androidx.core.ktx)
  implementation(libs.material)
  implementation(libs.androidx.activity.compose)
  implementation(libs.androidx.compose.runtime)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.foundation)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.navigation.compose)
  implementation(libs.androidx.hilt.navigation.compose)
  implementation(libs.kotlinx.serialization.json)
  implementation(libs.kotlinx.coroutines.android)

  implementation(libs.hilt.android)
  ksp(libs.hilt.compiler)

  debugImplementation(libs.androidx.compose.ui.tooling)
  debugImplementation(libs.androidx.compose.ui.test.manifest)
  debugImplementation(libs.androidx.room.runtime)

  testImplementation(project(":core:testing"))
  testImplementation(libs.junit)
  testImplementation(libs.robolectric)
  testImplementation(libs.androidx.test.core)
  testImplementation(libs.androidx.junit)
  testImplementation(libs.androidx.compose.ui.test.junit4)
  testImplementation(libs.androidx.room.runtime)
  testImplementation(libs.androidx.room.ktx)
  testImplementation(libs.androidx.datastore.preferences)
  testImplementation(libs.google.tink.android)
  testImplementation(libs.kotlinx.coroutines.test)
  testImplementation(libs.turbine)
  testImplementation(libs.hilt.android.testing)
  kspTest(libs.hilt.compiler)

  androidTestImplementation(libs.androidx.espresso.core)
  androidTestImplementation(libs.androidx.junit)
}
