package com.cortex.engine.stub

import android.app.Activity
import android.os.Bundle
import android.webkit.WebView
import android.webkit.WebViewClient

/**
 * In-engine browser.
 *
 * The reference engine declares this activity `launchMode="singleTask"`, not
 * exported, with a VIEW intent filter, and opens support/announcement links in
 * it instead of leaving the app. Kept structurally identical.
 */
class InternalWebBrowser : Activity() {

    private var web: WebView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val view = WebView(this)
        view.settings.javaScriptEnabled = true
        view.webViewClient = WebViewClient()
        setContentView(view)
        web = view

        intent?.data?.toString()?.let { view.loadUrl(it) }
    }

    override fun onDestroy() {
        web?.destroy()
        web = null
        super.onDestroy()
    }
}
