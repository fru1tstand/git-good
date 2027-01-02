package me.fru1t.gitgood.core.database.dao

data class ExerciseCommitCountRow(
  val exerciseId: String,
  val commitCount: Int,
)

data class VersionCommitCountRow(
  val versionId: String,
  val commitCount: Int,
)

data class ExerciseTemplateRefRow(
  val exerciseId: String,
  val templateId: String,
)

data class StationTemplateRefRow(
  val templateId: String,
  val templateName: String,
)
