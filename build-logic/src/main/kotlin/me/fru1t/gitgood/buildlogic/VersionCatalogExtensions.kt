package me.fru1t.gitgood.buildlogic

import java.io.File
import java.util.Properties
import org.gradle.api.Project
import org.gradle.api.artifacts.VersionCatalog
import org.gradle.api.artifacts.VersionCatalogsExtension
import org.gradle.kotlin.dsl.getByType

internal val Project.libs: VersionCatalog
  get() = extensions.getByType<VersionCatalogsExtension>().named("libs")

internal fun Project.readRootSecretOrEmpty(key: String): String {
  val secretsFile: File = rootProject.file("secrets.properties")
  if (!secretsFile.isFile) return ""
  val props = Properties()
  secretsFile.inputStream().use { props.load(it) }
  return props.getProperty(key)?.trim().orEmpty()
}
