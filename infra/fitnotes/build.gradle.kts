plugins {
  alias(libs.plugins.gitgood.android.library)
  alias(libs.plugins.ksp)
  alias(libs.plugins.hilt)
}

android {
  namespace = "me.fru1t.gitgood.infra.fitnotes"
}

dependencies {
  implementation(project(":core:model"))
  implementation(project(":core:contracts"))

  implementation(libs.androidx.core.ktx)
  implementation(libs.kotlinx.coroutines.core)

  implementation(libs.hilt.android)
  ksp(libs.hilt.compiler)

  testImplementation(project(":core:testing"))
  testImplementation(libs.robolectric)
  testImplementation(libs.androidx.test.core)
  testImplementation(libs.androidx.junit)
}
