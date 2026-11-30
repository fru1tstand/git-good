plugins {
  alias(libs.plugins.gitgood.jvm.library)
  alias(libs.plugins.kotlin.serialization)
}

dependencies {
  implementation(project(":core:model"))
  implementation(project(":core:contracts"))
  implementation(project(":engine:capacity"))
  implementation(project(":engine:prediction"))
  implementation(project(":engine:calibration"))
  implementation(project(":engine:xp"))
  implementation(libs.kotlinx.coroutines.core)
  implementation(libs.kotlinx.serialization.json)
  implementation(libs.javax.inject)

  testImplementation(project(":core:testing"))
}
