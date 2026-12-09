package com.auralis.music.vip

import com.auralis.music.core.model.Track
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VipModelsAndTitleTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun cleanTitle_stripsCreatorPrefixAcrossFormats() {
        assertEquals("Sisa Rasa", Track.cleanTitle("Mahalini - Sisa Rasa", "HITS Records"))
        assertEquals("sisa rasa", Track.cleanTitle("mahalini-sisa rasa", "Mahalini"))
        assertEquals("Monokrom", Track.cleanTitle("TULUS - Monokrom", "Tulus"))
        assertEquals("Anti-Hero", Track.cleanTitle("Anti-Hero", "Taylor Swift"))
    }

    @Test
    fun vipConfigResponse_parsesBackendJsonWithBcaAndQris() {
        val raw = """
            {
              "success": true,
              "packages": [
                {
                  "id": "vip_30",
                  "name": "VIP 30 Hari",
                  "durationDays": 30,
                  "isLifetime": false,
                  "price": 5000,
                  "active": true,
                  "badge": "Hemat",
                  "benefits": ["Ekspor Video Poster Live 1080p MP4"]
                }
              ],
              "paymentConfig": {
                "bca": {
                  "bankName": "BCA",
                  "accountNumber": "0462086910",
                  "accountName": "Zellora Official",
                  "configured": true
                },
                "qris": {
                  "mode": "STATIC_ADMIN_VERIFIED",
                  "merchantName": "Zellora Official",
                  "autoVerifySupported": false
                }
              },
              "serverTime": 1796824303000
            }
        """.trimIndent()

        val parsed = json.decodeFromString<VipConfigResponse>(raw)
        assertTrue(parsed.success)
        assertEquals(1, parsed.packages.size)
        assertEquals(5000L, parsed.packages.first().price)
        assertEquals("0462086910", parsed.paymentConfig?.bca?.accountNumber)
        assertEquals("STATIC_ADMIN_VERIFIED", parsed.paymentConfig?.qris?.mode)
    }
}
