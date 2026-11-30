plugins {
  alias(libs.plugins.gitgood.android.library)
  alias(libs.plugins.kotlin.serialization)
  alias(libs.plugins.ksp)
  alias(libs.plugins.hilt)
  alias(libs.plugins.room)
}

android {
  namespace = "me.fru1t.gitgood.core.database"
  sourceSets {
    getByName("test").assets.directories.add("$projectDir/schemas")
  }
}

room {
  schemaDirectory("$projectDir/schemas")
}

dependencies {
  implementation(project(":core:model"))
  implementation(project(":core:contracts"))

  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.room.runtime)
  implementation(libs.androidx.room.ktx)
  ksp(libs.androidx.room.compiler)

  implementation(libs.hilt.android)
  ksp(libs.hilt.compiler)

  implementation(libs.kotlinx.coroutines.core)
  implementation(libs.kotlinx.serialization.json)

  testImplementation(project(":core:testing"))
  testImplementation(libs.androidx.room.testing)
  testImplementation(libs.robolectric)
  testImplementation(libs.androidx.test.core)
  testImplementation(libs.androidx.junit)
}
