package com.android.packageinstaller

import android.app.Activity
import android.os.Bundle

/**
 * Archived-app restore dialogs keep their stock component names so the
 * platform finds them, but NX Installer only explains that restore is not
 * supported yet.
 */
open class UnarchiveActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Hidden.hideOverlays(window)
        NxSheet(this) { finish() }.show(
            null, getString(R.string.app_name),
            messageText = getString(R.string.unarchive_unsupported),
            primaryAction = NxSheet.Action(getString(R.string.done)) { finish() },
        )
    }
}

class UnarchiveErrorActivity : UnarchiveActivity()
