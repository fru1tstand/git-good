package me.fru1t.gitgood.buildlogic

import java.time.Duration
import com.android.build.api.dsl.LibraryExtension
import org.gradle.api.JavaVersion
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.tasks.testing.Test
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies
import org.gradle.kotlin.dsl.withType
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.tasks.KotlinJvmCompile

class AndroidLibraryConventionPlugin : Plugin<Project> {
  override fun apply(target: Project) = with(target) {
    // AGP 9.2.1 built-in Kotlin: NEVER apply org.jetbrains.kotlin.android
    pluginManager.apply("com.android.library")

    extensions.configure<LibraryExtension> {
      compileSdk {
        version = release(36) {
          minorApiLevel = 1
        }
      }

      defaultConfig {
        minSdk = 28
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
      }

      compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
      }

      testOptions {
        // Pin Robolectric test SDK in one place across all Android library & feature modules
        targetSdk = 35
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

    val devKey = readRootSecretOrEmpty("GEMINI_DEV_API_KEY")
    tasks.withType<Test>().configureEach {
      // Fail fast on infinite Compose animations or deadlocks instead of hanging 5+ minutes
      timeout.set(Duration.ofMinutes(3))
      if (devKey.isNotEmpty()) {
        systemProperty("GEMINI_DEV_API_KEY", devKey)
      }
    }

    dependencies {
      add("testImplementation", libs.findLibrary("junit").get())
      add("testImplementation", libs.findLibrary("kotlinx-coroutines-test").get())
      add("testImplementation", libs.findLibrary("turbine").get())
    }
  }
}
