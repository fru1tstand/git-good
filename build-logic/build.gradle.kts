plugins {
  `kotlin-dsl`
}

group = "me.fru1t.gitgood.buildlogic"

java {
  sourceCompatibility = JavaVersion.VERSION_21
  targetCompatibility = JavaVersion.VERSION_21
}

dependencies {
  compileOnly(libs.android.gradlePlugin)
  compileOnly(libs.kotlin.gradlePlugin)
  compileOnly(libs.compose.gradlePlugin)
  compileOnly(libs.ksp.gradlePlugin)
  compileOnly(libs.hilt.gradlePlugin)
  compileOnly(libs.room.gradlePlugin)
}

gradlePlugin {
  plugins {
    register("jvmLibrary") {
      id = "gitgood.jvm.library"
      implementationClass = "me.fru1t.gitgood.buildlogic.JvmLibraryConventionPlugin"
    }
    register("androidLibrary") {
      id = "gitgood.android.library"
      implementationClass = "me.fru1t.gitgood.buildlogic.AndroidLibraryConventionPlugin"
    }
    register("androidFeature") {
      id = "gitgood.android.feature"
      implementationClass = "me.fru1t.gitgood.buildlogic.AndroidFeatureConventionPlugin"
    }
    register("rootBoundaries") {
      id = "gitgood.root.boundaries"
      implementationClass = "me.fru1t.gitgood.buildlogic.ModuleBoundariesConventionPlugin"
    }
  }
}
