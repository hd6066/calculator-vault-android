package com.calculator.app.vault

import android.media.MediaDataSource

/** Feeds Android's MediaPlayer with decrypted bytes on demand, so a hidden video can be played and seeked without a plain copy on disk. */
class VaultMediaSource(private val reader: RandomAccessReader) : MediaDataSource() {
    override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int =
        try { reader.read(position, buffer, offset, size) } catch (e: Exception) { -1 }

    override fun getSize(): Long = reader.plainSize

    override fun close() {
        reader.close()
    }
}
