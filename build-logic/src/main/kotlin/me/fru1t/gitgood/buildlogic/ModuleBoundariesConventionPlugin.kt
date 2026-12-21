package me.fru1t.gitgood.buildlogic

import java.io.File
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.artifacts.ProjectDependency
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.MapProperty
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault

class ModuleBoundariesConventionPlugin : Plugin<Project> {
  override fun apply(target: Project) = with(target) {
    require(this == rootProject) { "gitgood.root.boundaries must only be applied to the root project." }

    val taskProvider = tasks.register("checkModuleBoundaries", CheckModuleBoundariesTask::class.java) {
      group = "verification"
      description = "Enforces ARCHITECTURE.md §3 module dependency and pure-JVM import boundaries."
    }

    gradle.projectsEvaluated {
      val mainDepsByModule = linkedMapOf<String, List<String>>()
      val testDepsByModule = linkedMapOf<String, List<String>>()
      val pluginsByModule = linkedMapOf<String, List<String>>()
      val pureJvmSourceRoots = linkedMapOf<String, List<String>>()

      val mainConfigNames = setOf("api", "implementation", "compileOnly", "runtimeOnly", "debugImplementation", "releaseImplementation")

      subprojects.filter { it.subprojects.isEmpty() }.forEach { sub ->
        val path = sub.path
        val mainDeps = linkedSetOf<String>()
        val testDeps = linkedSetOf<String>()

        sub.configurations.forEach { cfg ->
          val projectPaths = cfg.dependencies
            .withType(ProjectDependency::class.java)
            .map { dep -> dep.path }
            .filter { depPath -> depPath != path }
          if (projectPaths.isNotEmpty()) {
            val lower = cfg.name.lowercase()
            if (cfg.name in mainConfigNames || (!lower.contains("test") && (lower.endsWith("implementation") || lower.endsWith("api")))) {
              mainDeps.addAll(projectPaths)
            } else if (lower.contains("test")) {
              testDeps.addAll(projectPaths)
            }
          }
        }

        val appliedKnownPlugins = mutableListOf<String>()
        listOf(
          "com.android.application",
          "com.android.library",
          "org.jetbrains.kotlin.android",
          "org.jetbrains.kotlin.jvm",
        ).forEach { id ->
          if (sub.pluginManager.hasPlugin(id)) appliedKnownPlugins.add(id)
        }

        mainDepsByModule[path] = mainDeps.sorted()
        testDepsByModule[path] = testDeps.sorted()
        pluginsByModule[path] = appliedKnownPlugins

        if (isPureJvmModule(path)) {
          pureJvmSourceRoots[path] = listOf(sub.file("src").absolutePath)
        }
      }

      taskProvider.configure {
        this.allLeafModules.set(mainDepsByModule.keys.sorted())
        this.mainDeps.set(mainDepsByModule)
        this.testDeps.set(testDepsByModule)
        this.appliedPlugins.set(pluginsByModule)
        this.pureJvmSrcDirs.set(pureJvmSourceRoots)
      }
    }
  }

  companion object {
    internal fun isPureJvmModule(path: String): Boolean =
      path in setOf(":core:model", ":core:contracts", ":core:domain", ":core:testing") ||
        path.startsWith(":engine:") ||
        path.startsWith(":tools:")
  }
}

@DisableCachingByDefault(because = "Fast static boundary verification across module graph and pure-JVM sources")
abstract class CheckModuleBoundariesTask : DefaultTask() {

  @get:Input
  abstract val allLeafModules: ListProperty<String>

  @get:Input
  abstract val mainDeps: MapProperty<String, List<String>>

  @get:Input
  abstract val testDeps: MapProperty<String, List<String>>

  @get:Input
  abstract val appliedPlugins: MapProperty<String, List<String>>

  @get:Input
  abstract val pureJvmSrcDirs: MapProperty<String, List<String>>

  @TaskAction
  fun verify() {
    val violations = mutableListOf<String>()
    val allModules = allLeafModules.get().toSet()
    val engineModules = allModules.filter { it.startsWith(":engine:") }.toSet()

    allModules.forEach { modulePath ->
      val plugins = appliedPlugins.get()[modulePath].orEmpty()
      val main = mainDeps.get()[modulePath].orEmpty()
      val test = testDeps.get()[modulePath].orEmpty()

      // 1. AGP 9 built-in Kotlin rule: NO module may apply org.jetbrains.kotlin.android
      if ("org.jetbrains.kotlin.android" in plugins) {
        violations += "$modulePath applies forbidden 'org.jetbrains.kotlin.android' (AGP 9.2.1 built-in Kotlin required)."
      }

      // 2. Pure-JVM rule: no Android plugin
      if (ModuleBoundariesConventionPlugin.isPureJvmModule(modulePath)) {
        if ("com.android.library" in plugins || "com.android.application" in plugins) {
          violations += "$modulePath is a pure-JVM module and MUST NOT apply an Android Gradle plugin."
        }
      }

      // 3. Allowed project() dependencies per ARCHITECTURE.md §3
      val (allowedMain, allowedTest) = allowedDependenciesFor(modulePath, allModules, engineModules)
        ?: run {
          violations += "Unrecognized module '$modulePath' not covered by ARCHITECTURE.md §3 boundary rules."
          return@forEach
        }

      main.filterNot { it in allowedMain }.forEach { forbidden ->
        violations += "$modulePath has forbidden main dependency on project('$forbidden'). Allowed: $allowedMain"
      }
      test.filterNot { it in allowedTest }.forEach { forbidden ->
        violations += "$modulePath has forbidden test dependency on project('$forbidden'). Allowed: $allowedTest"
      }
    }

    // 4. Scan pure-JVM source files for forbidden `android.*` imports
    val androidImportRegex = Regex("""^\s*import\s+android\.""")
    pureJvmSrcDirs.get().forEach { (modulePath, roots) ->
      roots.map(::File).filter(File::exists).forEach { srcRoot ->
        srcRoot.walkTopDown()
          .filter { it.isFile && (it.extension == "kt" || it.extension == "java") }
          .forEach { file ->
            file.useLines { lines ->
              lines.forEachIndexed { idx, line ->
                if (androidImportRegex.containsMatchIn(line)) {
                  violations += "$modulePath contains forbidden android.* import at ${file.name}:${idx + 1}: '${line.trim()}'"
                }
              }
            }
          }
      }
    }

    if (violations.isNotEmpty()) {
      val report = buildString {
        appendLine("Module boundary verification FAILED with ${violations.size} violation(s):")
        violations.forEach { appendLine("  - $it") }
      }
      throw GradleException(report)
    }
    logger.lifecycle("checkModuleBoundaries PASSED across ${allModules.size} modules.")
  }

  private fun allowedDependenciesFor(
    modulePath: String,
    allModules: Set<String>,
    engineModules: Set<String>,
  ): Pair<Set<String>, Set<String>>? = when {
    modulePath == ":core:model" ->
      emptySet<String>() to emptySet()

    modulePath == ":core:contracts" ->
      setOf(":core:model") to setOf(":core:model")

    modulePath.startsWith(":engine:") ->
      setOf(":core:model", ":core:contracts") to setOf(":core:model", ":core:contracts")

    modulePath == ":core:domain" -> {
      val main = setOf(":core:model", ":core:contracts") + engineModules
      main to (main + ":core:testing")
    }

    modulePath == ":core:testing" -> {
      val allowed = setOf(":core:model", ":core:contracts") + engineModules + ":core:domain"
      allowed to allowed
    }

    modulePath == ":tools:sim" -> {
      val allowed = setOf(":core:model", ":core:contracts", ":core:domain", ":core:testing") + engineModules
      allowed to allowed
    }

    modulePath == ":core:ui-common" -> {
      val main = setOf(":core:model", ":core:contracts")
      main to (main + ":core:testing")
    }

    modulePath == ":core:database" || modulePath == ":core:prefs" || modulePath.startsWith(":infra:") -> {
      val main = setOf(":core:model", ":core:contracts")
      main to (main + ":core:testing")
    }

    modulePath.startsWith(":feature:") -> {
      val main = setOf(":core:model", ":core:contracts", ":core:ui-common")
      main to (main + ":core:testing")
    }

    modulePath == ":app" ->
      (allModules - ":core:testing") to allModules

    else -> null
  }
}
