package com.iven.musicplayergo.photos

import org.junit.Assert.*
import org.junit.Test

class ModelDownloadTest {
    @Test fun refusesCleartextAndCredentialsBeforeOpeningAConnection() {
        var networkChecks = 0
        ModelDownload { networkChecks++ }.use { download ->
            for (url in listOf("http://example.com/model", "https://user:password@example.com/model")) {
                assertThrows(IllegalArgumentException::class.java) { download.open(url) }
            }
        }
        assertEquals(0, networkChecks)
    }
    @Test fun cancelledOrMeteredOperationsCannotStartNetworkRequests() {
        val cancelled = ModelDownload()
        cancelled.close()
        assertThrows(IllegalStateException::class.java) { cancelled.open("https://example.com/model") }
        ModelDownload { error("Metered network requires consent") }.use { download ->
            assertThrows(IllegalStateException::class.java) { download.open("https://example.com/model") }
        }
    }
}
