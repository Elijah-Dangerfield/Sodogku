package com.sodogku.libraries.navigation.impl

import com.sodogku.libraries.core.Catching
import com.sodogku.libraries.core.logging.KLog
import com.sodogku.libraries.navigation.WebLinkLauncher
import me.tatarka.inject.annotations.Inject
import platform.Foundation.NSURL
import platform.UIKit.UIApplication
import software.amazon.lastmile.kotlin.inject.anvil.AppScope
import software.amazon.lastmile.kotlin.inject.anvil.ContributesBinding
import software.amazon.lastmile.kotlin.inject.anvil.SingleIn

@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
class IosWebLinkLauncher internal constructor(
    private val openUrl: (NSURL, (Boolean) -> Unit) -> Unit,
) : WebLinkLauncher {

    @Inject
    constructor() : this({ url, completion ->
        UIApplication.sharedApplication.openURL(
            url = url,
            options = emptyMap<Any?, Any?>(),
            completionHandler = completion,
        )
    })

    override fun open(url: String): Catching<Unit> = Catching {
        val targetUrl = requireNotNull(NSURL.URLWithString(url)) {
            "Invalid url: $url"
        }
        // canOpenURL can reject an undeclared scheme even when openURL can open it.
        openUrl(targetUrl) { opened ->
            if (!opened) KLog.e { "iOS could not open web link: $url" }
        }
    }
}
