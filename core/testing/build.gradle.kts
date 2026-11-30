plugins {
  alias(libs.plugins.gitgood.jvm.library)
  alias(libs.plugins.kotlin.serialization)
}

dependencies {
  api(project(":core:model"))
  api(project(":core:contracts"))
  api(libs.kotlinx.coroutines.core)
  api(libs.kotlinx.coroutines.test)
  implementation(libs.kotlinx.serialization.json)
  implementation(libs.javax.inject)
}
