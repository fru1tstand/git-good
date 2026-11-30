plugins {
  alias(libs.plugins.gitgood.jvm.library)
}

dependencies {
  implementation(project(":core:model"))
  implementation(project(":core:contracts"))
  implementation(libs.kotlinx.coroutines.core)
  implementation(libs.javax.inject)
}
