package com.hydrafit.app.feature.settings

import androidx.compose.ui.platform.UriHandler

/** A device with no browser or handler for the link simply stays put instead of crashing. */
internal fun UriHandler.openExternal(url: String) {
    try {
        openUri(url)
    } catch (_: IllegalArgumentException) {
        // Nothing can handle the link.
    }
}
