package com.calculator.app.calc

import com.calculator.app.update.UpdateChecker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateCheckerTest {
    @Test fun versionComparison() {
        assertTrue(UpdateChecker.isNewer("v0.2.1", "0.2.0"))
        assertTrue(UpdateChecker.isNewer("0.10.0", "0.9.0"))
        assertTrue(UpdateChecker.isNewer("1.0", "0.9.9"))
        assertFalse(UpdateChecker.isNewer("0.2.0", "0.2.0"))
        assertFalse(UpdateChecker.isNewer("v1.0", "1.0.0"))
        assertFalse(UpdateChecker.isNewer("0.1.9", "0.2.0"))
        assertFalse(UpdateChecker.isNewer("0.2.0-beta", "0.2.0"))
    }

    @Test fun onlyOwnReleaseUrlsAreTrusted() {
        val repo = "hd6066/calculator-vault-android"
        assertTrue(UpdateChecker.isTrustedAssetUrl("https://github.com/$repo/releases/download/v1/a.apk", repo))
        assertFalse(UpdateChecker.isTrustedAssetUrl("http://github.com/$repo/releases/download/v1/a.apk", repo))
        assertFalse(UpdateChecker.isTrustedAssetUrl("https://evil.example/$repo/releases/download/v1/a.apk", repo))
        assertFalse(UpdateChecker.isTrustedAssetUrl("https://github.com/other/repo/releases/download/v1/a.apk", repo))
    }

    @Test fun shaParsing() {
        val h = "a".repeat(64)
        assertEquals(h, UpdateChecker.parseSha("$h  Calculator-v1.apk\n"))
        assertEquals(h, UpdateChecker.parseSha(h.uppercase()))
        assertNull(UpdateChecker.parseSha("not a hash"))
    }
}
