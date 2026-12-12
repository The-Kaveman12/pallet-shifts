package com.thekaveman.myshifts.ui

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature
import com.thekaveman.myshifts.data.KronosClient

/**
 * Costco's real sign-in page (Ping, then UKG) inside the app. The user types their password and does
 * MFA themselves; password-manager autofill works here like in a browser. The app only keeps the resulting cookies.
 */
@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun LoginScreen(onLoggedIn: () -> Unit, onClose: () -> Unit) {
    var loading by remember { mutableStateOf(true) }
    var title by remember { mutableStateOf("Sign in") }
    var webView by remember { mutableStateOf<WebView?>(null) }

    BackHandler {
        val wv = webView
        if (wv != null && wv.canGoBack()) wv.goBack() else onClose()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title, maxLines = 1) },
                navigationIcon = {
                    IconButton(onClick = onClose) { Icon(Icons.Default.Close, contentDescription = "Close") }
                },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        // WebAuthn is off in WebView by default, so Costco's page hides "Security Key".
                        // Browser mode: the credential is requested for the page's own origin (login.costco.com),
                        // not for this app, so it works without Costco listing the app anywhere.
                        if (WebViewFeature.isFeatureSupported(WebViewFeature.WEB_AUTHENTICATION)) {
                            WebSettingsCompat.setWebAuthenticationSupport(
                                settings, WebSettingsCompat.WEB_AUTHENTICATION_SUPPORT_FOR_BROWSER,
                            )
                        }
                        val cookies = CookieManager.getInstance()
                        cookies.setAcceptCookie(true)
                        // UKG renews its 30-minute session through its Auth0 sign-in domain, which needs
                        // third-party cookies. Browsers that block them log you out of the web page after ~30 minutes.
                        cookies.setAcceptThirdPartyCookies(this, true)

                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                                val url = request.url
                                if (url.scheme == "http" || url.scheme == "https") return false
                                // e.g. a link that opens an authenticator app.
                                try {
                                    view.context.startActivity(Intent(Intent.ACTION_VIEW, url))
                                } catch (_: ActivityNotFoundException) {
                                }
                                return true
                            }

                            override fun onPageStarted(view: WebView, url: String, favicon: android.graphics.Bitmap?) {
                                loading = true
                            }

                            override fun onPageFinished(view: WebView, url: String) {
                                loading = false
                                title = Uri.parse(url).host ?: "Sign in"
                                cookies.flush()
                                val onUkg = url.startsWith(KronosClient.BASE + "/wfd/")
                                if (onUkg && KronosClient.hasSessionCookies()) onLoggedIn()
                            }
                        }
                        loadUrl(KronosClient.SCHEDULE_PAGE)
                        webView = this
                    }
                },
                onRelease = { it.destroy() },
            )
        }
    }
}
