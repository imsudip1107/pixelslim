package dev.pixelslim.ui.navigation

import android.net.Uri
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * Navigation routes for all 8 screens in PixelSlim.
 */
object AppRoutes {
    const val HOME = "home"
    const val HISTORY = "history"
    const val SETTINGS = "settings"

    const val SELECT_PATTERN = "select?mode={mode}&preset={preset}"
    const val EDITOR_PATTERN = "editor/{imageId}?preset={preset}"
    const val BATCH = "batch"
    const val COMPARISON_PATTERN = "comparison/{recordId}"
    const val METADATA_PATTERN = "metadata/{imageId}"

    const val ARG_MODE = "mode"
    const val ARG_PRESET = "preset"
    const val ARG_IMAGE_ID = "imageId"
    const val ARG_RECORD_ID = "recordId"

    const val MODE_SINGLE = "single"
    const val MODE_BATCH = "batch"

    fun select(mode: String = MODE_SINGLE, presetId: String? = null): String {
        val safePreset = presetId?.let(Uri::encode).orEmpty()
        return "select?mode=$mode&preset=$safePreset"
    }

    fun editor(imageId: String, presetId: String? = null): String {
        val safePreset = presetId?.let(Uri::encode).orEmpty()
        return "editor/${Uri.encode(imageId)}?preset=$safePreset"
    }

    fun comparison(recordId: String): String = "comparison/${Uri.encode(recordId)}"

    fun metadata(imageId: String): String = "metadata/${Uri.encode(imageId)}"

    val bottomBarRoutes: Set<String> = setOf(HOME, HISTORY, SETTINGS)
}

enum class TopLevelDestination(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
) {
    HOME(
        route = AppRoutes.HOME,
        label = "Home",
        selectedIcon = Icons.Filled.Home,
        unselectedIcon = Icons.Outlined.Home,
    ),
    HISTORY(
        route = AppRoutes.HISTORY,
        label = "History",
        selectedIcon = Icons.Filled.History,
        unselectedIcon = Icons.Outlined.History,
    ),
    SETTINGS(
        route = AppRoutes.SETTINGS,
        label = "Settings",
        selectedIcon = Icons.Filled.Settings,
        unselectedIcon = Icons.Outlined.Settings,
    ),
}
