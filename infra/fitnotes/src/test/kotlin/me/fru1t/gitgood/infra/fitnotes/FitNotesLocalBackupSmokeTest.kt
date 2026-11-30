package me.fru1t.gitgood.infra.fitnotes

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.File
import kotlinx.coroutines.test.runTest
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.history.FitNotesSource
import me.fru1t.gitgood.core.contracts.history.FitNotesSourceFormat
import me.fru1t.gitgood.core.testing.common.FakeDispatcherProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class FitNotesLocalBackupSmokeTest {

  @Test
  fun localTrainingDataBackups_parseStructurallyWhenPresent() = runTest {
    val trainingDataDir = generateSequence(File(".").canonicalFile) { it.parentFile }
      .map { File(it, "training_data") }
      .firstOrNull { it.isDirectory }
    val backupFiles = trainingDataDir
      ?.listFiles { file -> file.isFile && file.extension.equals("fitnotes", ignoreCase = true) }
      ?.sortedBy { it.name }
      .orEmpty()

    Assume.assumeTrue("Skipping optional local training_data smoke test", backupFiles.isNotEmpty())

    val context = ApplicationProvider.getApplicationContext<Context>()
    val reader = FitNotesSourceReaderImpl(
      context = context,
      dispatchers = FakeDispatcherProvider(),
    )

    for (backupFile in backupFiles) {
      val result = reader.readSource(FitNotesSource.SqliteBackup(Uri.fromFile(backupFile).toString()))
      assertTrue("Expected Ok parse result", result is AppResult.Ok)
      val bundle = (result as AppResult.Ok).value
      assertEquals(FitNotesSourceFormat.FITNOTES_SQLITE, bundle.sourceFormat)
      assertTrue(bundle.workoutRows.isNotEmpty())
      assertTrue(bundle.exerciseMetadata.isNotEmpty())
      assertTrue(bundle.ignoredNonBodyweightRowCount >= 0)
    }
  }
}
