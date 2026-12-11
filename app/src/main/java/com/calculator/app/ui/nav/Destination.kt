package com.calculator.app.ui.nav

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.ui.graphics.vector.ImageVector

/** [plannedPhase] != null means the feature is NOT implemented yet; it is shown honestly as "Soon". */
enum class Destination(
    val title: String,
    val icon: ImageVector,
    val section: String,
    val plannedPhase: String? = null,
    val description: String = "",
) {
    Calculator("Calculator", Icons.Outlined.Calculate, "Calculator"),
    Scientific("Scientific Calculator", Icons.Outlined.Science, "Calculator"),
    Solver("Mathematical Solver", Icons.Outlined.Functions, "Calculator", "Later",
        "Equation solver, matrices and unit converter are planned after the core phases."),
    History("Calculation History", Icons.Outlined.History, "History"),
    PrivateVault("Private Vault", Icons.Outlined.Lock, "Vault", "Phases 4–6",
        "Encrypted vault dashboard. It will require your PIN or biometrics before anything is shown."),
    PhotoVault("Photo Vault", Icons.Outlined.PhotoLibrary, "Vault", "Phase 6",
        "Import photos with the Android Photo Picker into encrypted app-private storage."),
    VideoVault("Video Vault", Icons.Outlined.VideoLibrary, "Vault", "Phase 6",
        "Import videos (streamed, never loaded fully into memory) into encrypted storage."),
    FileVault("File Vault", Icons.Outlined.Description, "Vault", "Phase 6",
        "Import individual files through the system file picker."),
    FolderManager("Folder Manager", Icons.Outlined.FolderOpen, "Vault", "Phase 7",
        "Import whole folder trees and organise them with tags, favourites and search."),
    AppPrivacy("App Privacy", Icons.Outlined.Apps, "Privacy & Security", "Phase 9",
        "An honest privacy dashboard: permitted app list, shortcuts and guidance. Android does not let an ordinary app hide other apps system-wide, so this section will never promise that."),
    DecoyVault("Decoy Vault", Icons.Outlined.VisibilityOff, "Privacy & Security", "Phase 5",
        "Optional second PIN that opens a separate, harmless vault view."),
    SecurityCenter("Security Center", Icons.Outlined.Security, "Privacy & Security", "Phase 5",
        "PIN, biometrics, auto-lock, screenshot protection and failed-attempt log."),
    Backup("Backup & Restore", Icons.Outlined.Backup, "Privacy & Security", "Phase 8",
        "Encrypted backup archive with recovery key."),
    Storage("Storage Manager", Icons.Outlined.Storage, "Privacy & Security", "Phase 10",
        "Vault storage usage and cleanup."),
    Settings("Settings", Icons.Outlined.Settings, "App"),
    About("About", Icons.Outlined.Info, "App"),
}
