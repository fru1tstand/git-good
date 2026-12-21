plugins {
  alias(libs.plugins.gitgood.jvm.library)
  application
  alias(libs.plugins.kotlin.serialization)
}

application {
  mainClass.set("me.fru1t.gitgood.tools.sim.MainKt")
}

dependencies {
  implementation(project(":core:model"))
  implementation(project(":core:contracts"))
  implementation(project(":core:domain"))
  implementation(project(":core:testing"))
  implementation(project(":engine:capacity"))
  implementation(project(":engine:prediction"))
  implementation(project(":engine:calibration"))
  implementation(project(":engine:xp"))

  implementation(libs.kotlinx.coroutines.core)
  implementation(libs.kotlinx.serialization.json)
  implementation(libs.sqlite.jdbc)
  implementation(libs.javax.inject)
}

val catalogAssetPath = rootProject.file("core/database/src/main/assets/catalog/curated_exercises.json").absolutePath

tasks.named<JavaExec>("run") {
  workingDir = rootProject.projectDir
  systemProperty("gitgood.catalog.path", catalogAssetPath)
}

tasks.named<Test>("test") {
  systemProperty("gitgood.catalog.path", catalogAssetPath)
}
