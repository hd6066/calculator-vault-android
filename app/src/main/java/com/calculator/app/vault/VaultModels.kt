package com.calculator.app.vault

enum class VaultKind { PHOTO, VIDEO, FILE }

/** What the UI may know about a stored item. The content key never leaves [VaultRepository]. */
data class VaultEntry(
    val id: String,
    val name: String,
    val mime: String,
    val size: Long,
    val kind: VaultKind,
    val addedAt: Long,
    val hasThumb: Boolean,
)

class VaultException(message: String) : Exception(message)
