package pk.offer.urduawaz.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Privacy guard: the manifest must never gain an INTERNET (or other
 * network) permission. That absence is the proof message text cannot
 * leave the phone.
 */
class ManifestPrivacyTest {

    private fun manifestText(): String {
        val candidates = listOf(
            File("src/main/AndroidManifest.xml"),
            File("app/src/main/AndroidManifest.xml")
        )
        val file = candidates.firstOrNull { it.exists() }
            ?: error("AndroidManifest.xml not found from ${File(".").absolutePath}")
        return file.readText()
    }

    @Test
    fun noInternetPermission() {
        val manifest = manifestText()
        val permissionLines = manifest.lines().filter { it.contains("uses-permission") }
        assertFalse(permissionLines.any { it.contains("INTERNET") })
        assertFalse(permissionLines.any { it.contains("ACCESS_NETWORK_STATE") })
        assertFalse(permissionLines.any { it.contains("ACCESS_WIFI_STATE") })
    }

    @Test
    fun servicesDeclared() {
        val manifest = manifestText()
        assertTrue(manifest.contains("WhatsAppNotificationListener"))
        assertTrue(manifest.contains("WhatsAppChatReaderService"))
        assertTrue(manifest.contains("BIND_NOTIFICATION_LISTENER_SERVICE"))
        assertTrue(manifest.contains("BIND_ACCESSIBILITY_SERVICE"))
    }

    @Test
    fun accessibilityLimitedToWhatsApp() {
        val candidates = listOf(
            File("src/main/res/xml/accessibility_service_config.xml"),
            File("app/src/main/res/xml/accessibility_service_config.xml")
        )
        val file = candidates.firstOrNull { it.exists() }
            ?: error("accessibility_service_config.xml not found")
        val config = file.readText()
        assertTrue(config.contains("android:packageNames=\"com.whatsapp\""))
    }
}
