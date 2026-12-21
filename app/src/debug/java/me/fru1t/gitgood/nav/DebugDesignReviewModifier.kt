package me.fru1t.gitgood.nav

import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId

/**
 * Debug-only root modifier that exposes Compose `testTag`s as Android `resource-id`s
 * in `android layout` / UIAutomator dumps and stamps the active [routeTag] for
 * external design-review tools. Stripped to a no-op in release builds.
 */
internal fun Modifier.debugDesignReviewRoot(routeTag: String): Modifier =
  this
    .semantics { testTagsAsResourceId = true }
    .testTag("gg_route:$routeTag")
