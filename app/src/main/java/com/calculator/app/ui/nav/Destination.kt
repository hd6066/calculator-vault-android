package com.calculator.app.ui.nav

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.ui.graphics.vector.ImageVector
import com.calculator.app.vault.VaultKind

/** What the side menu shows: only ordinary calculator things. Vault features are NOT listed here. */
enum class Destination(val title: String, val icon: ImageVector, val section: String) {
    Calculator("Calculator", Icons.Outlined.Calculate, "Calculator"),
    Scientific("Scientific Calculator", Icons.Outlined.Science, "Calculator"),
    Tools("Tools", Icons.Outlined.Build, "Calculator"),
    History("Calculation History", Icons.Outlined.History, "History"),
    Settings("Settings", Icons.Outlined.Settings, "App"),
    About("About", Icons.Outlined.Info, "App"),
}

/** Private dashboard tiles. Reachable only after typing the secret code in the calculator. */
enum class VaultItem(
    val title: String,
    val icon: ImageVector,
    val phase: String,
    val description: String,
    val kind: VaultKind? = null, // non-null = a vault section
    val ready: Boolean = false, // implemented without being a section (e.g. Safe Copy)
) {
    PhotoVault("Photo Vault", Icons.Outlined.PhotoLibrary, "Phase 6",
        "Import photos into encrypted app-private storage.", VaultKind.PHOTO),
    VideoVault("Video Vault", Icons.Outlined.VideoLibrary, "Phase 6",
        "Import videos (streamed) into encrypted storage and play them inside the app.", VaultKind.VIDEO),
    FileVault("File Vault", Icons.Outlined.Description, "Phase 6",
        "Import any files into encrypted storage.", VaultKind.FILE),
    FolderManager("Folder Manager", Icons.Outlined.FolderOpen, "Phase 7",
        "Import whole folders and organise them with tags, favourites and search."),
    DecoyVault("Decoy Vault", Icons.Outlined.VisibilityOff, "Phase 5b",
        "Optional second code that opens a separate, harmless dashboard."),
    SecurityCenter("Security Center", Icons.Outlined.Security, "Phase 5b",
        "Biometrics, auto-lock timeout and a failed-attempt log."),
    AppPrivacy("App Privacy", Icons.Outlined.Apps, "Phase 9",
        "An honest privacy dashboard. Android does not let an ordinary app hide other apps system-wide, so this will never promise that."),
    SafeCopy("Safe Copy & Restore", Icons.Outlined.Backup, "Now",
        "Keeps an encrypted copy outside the app so your vault survives uninstalling.", ready = true),
    Storage("Storage Manager", Icons.Outlined.Storage, "Phase 10", "Vault storage usage and cleanup."),
}
