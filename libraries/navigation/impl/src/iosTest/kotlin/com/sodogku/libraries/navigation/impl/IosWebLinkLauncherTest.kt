package com.sodogku.libraries.navigation.impl

import platform.Foundation.NSURL
import platform.UIKit.UIApplication
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Exercises the iOS launcher when scheme discovery says no but opening is supported.
 * UIKit's actual browser handoff is checked separately on an existing simulator.
 */
class IosWebLinkLauncherTest {

    @Test
    fun legalLinksOpenWithoutDependingOnSchemeDiscovery() {
        val openedUrls = mutableListOf<String>()
        val launcher = recordingLauncher(openedUrls)
        val urls = listOf(
            "https://nightjarlabs.llc/sodogku/terms",
            "https://nightjarlabs.llc/sodogku/privacy",
        )

        urls.forEach { url -> assertTrue(launcher.open(url).isSuccess) }

        assertEquals(urls, openedUrls, "A legal link was rejected before iOS could open it")
    }

    @Test
    fun aNegativeSchemeQueryDoesNotPreventAnOpenAttempt() {
        val url = "sodogku-link-regression://terms"
        assertFalse(UIApplication.sharedApplication.canOpenURL(requireNotNull(NSURL.URLWithString(url))))
        val openedUrls = mutableListOf<String>()

        assertTrue(recordingLauncher(openedUrls).open(url).isSuccess)

        assertEquals(listOf(url), openedUrls, "Scheme discovery blocked the actual open request")
    }

    private fun recordingLauncher(openedUrls: MutableList<String>) =
        IosWebLinkLauncher { url, completion ->
            openedUrls += requireNotNull(url.absoluteString)
            completion(true)
        }
}
