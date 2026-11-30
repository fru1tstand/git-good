package me.fru1t.gitgood.buildlogic

import com.android.build.api.dsl.LibraryExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies

class AndroidFeatureConventionPlugin : Plugin<Project> {
  override fun apply(target: Project) = with(target) {
    pluginManager.apply("gitgood.android.library")
    pluginManager.apply("org.jetbrains.kotlin.plugin.compose")
    pluginManager.apply("org.jetbrains.kotlin.plugin.serialization")
    pluginManager.apply("com.google.devtools.ksp")
    pluginManager.apply("com.google.dagger.hilt.android")

    extensions.configure<LibraryExtension> {
      buildFeatures {
        compose = true
      }
    }

    dependencies {
      add("implementation", project(":core:model"))
      add("implementation", project(":core:contracts"))
      add("implementation", project(":core:ui-common"))

      val composeBom = platform(libs.findLibrary("androidx-compose-bom").get())
      add("implementation", composeBom)
      add("testImplementation", composeBom)
      add("debugImplementation", composeBom)

      add("implementation", libs.findLibrary("androidx-core-ktx").get())
      add("implementation", libs.findLibrary("androidx-activity-compose").get())
      add("implementation", libs.findLibrary("androidx-compose-runtime").get())
      add("implementation", libs.findLibrary("androidx-compose-ui").get())
      add("implementation", libs.findLibrary("androidx-compose-ui-graphics").get())
      add("implementation", libs.findLibrary("androidx-compose-ui-tooling-preview").get())
      add("implementation", libs.findLibrary("androidx-compose-foundation").get())
      add("implementation", libs.findLibrary("androidx-compose-material3").get())

      add("implementation", libs.findLibrary("androidx-lifecycle-runtime-ktx").get())
      add("implementation", libs.findLibrary("androidx-lifecycle-runtime-compose").get())
      add("implementation", libs.findLibrary("androidx-lifecycle-viewmodel-ktx").get())
      add("implementation", libs.findLibrary("androidx-lifecycle-viewmodel-compose").get())
      add("implementation", libs.findLibrary("androidx-navigation-compose").get())

      add("implementation", libs.findLibrary("hilt-android").get())
      add("implementation", libs.findLibrary("androidx-hilt-navigation-compose").get())
      add("ksp", libs.findLibrary("hilt-compiler").get())

      add("implementation", libs.findLibrary("kotlinx-coroutines-android").get())
      add("implementation", libs.findLibrary("kotlinx-serialization-json").get())

      add("debugImplementation", libs.findLibrary("androidx-compose-ui-tooling").get())
      add("debugImplementation", libs.findLibrary("androidx-compose-ui-test-manifest").get())

      add("testImplementation", project(":core:testing"))
      add("testImplementation", libs.findLibrary("robolectric").get())
      add("testImplementation", libs.findLibrary("androidx-test-core").get())
      add("testImplementation", libs.findLibrary("androidx-junit").get())
      add("testImplementation", libs.findLibrary("androidx-compose-ui-test-junit4").get())
    }
  }
}
