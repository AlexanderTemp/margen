package com.aynicode.margen

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.viewinterop.AndroidView
import com.aynicode.margen.core.Site

/** The sites with free books. What is downloaded here lands in the library. */
@Composable
fun BrowserScreen(state: MargenState, model: MargenModel, onClose: () -> Unit) {
    var address by rememberSaveable { mutableStateOf(Site.entries.first().home) }
    var loading by remember { mutableStateOf(true) }
    var view by remember { mutableStateOf<WebView?>(null) }
    BackHandler { view?.takeIf { it.canGoBack() }?.goBack() ?: onClose() }

    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        Row(
            Modifier.fillMaxWidth().padding(Space.sm),
            horizontalArrangement = Arrangement.spacedBy(Space.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RoundIconButton(
                Phosphor.ArrowLeft,
                stringResource(R.string.back_to_library),
                onClick = onClose,
            )
            Text(
                stringResource(R.string.find_books),
                Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleLarge,
            )
        }
        ChoiceGroup(
            Site.entries,
            Site.of(address) ?: Site.entries.first(),
            { view?.loadUrl(it.home) },
            { it.label },
            Modifier.padding(horizontal = Space.md).padding(bottom = Space.sm),
        )
        if (loading || state.downloading) LinearProgressIndicator(Modifier.fillMaxWidth())
        AndroidView(
            factory = { context ->
                forget()
                browser(
                        context,
                        onPage = { url, busy ->
                            address = url
                            loading = busy
                        },
                        onBlocked = { model.say(R.string.blocked) },
                        onDownload = model::download,
                    )
                    .apply { loadUrl(address) }
                    .also { view = it }
            },
            modifier = Modifier.weight(1f).fillMaxWidth(),
            onRelease = {
                it.destroy()
                forget()
                // A closing page may still write: its analytics leave a cookie on the way out.
                Handler(Looper.getMainLooper()).postDelayed(::forget, 1_000)
            },
        )
    }
}

/**
 * Google's full-page advert takes the first tap and never shows here: the tapped link opens
 * instead.
 */
private const val REMEMBER_LINK =
    "addEventListener('click', e => { window.margenLink = e.target.closest?.('a[href]')?.href }, true)"
private const val FOLLOW_LINK =
    "if (window.margenLink?.startsWith('https:')) location.replace(window.margenLink)"

/** Nothing of a visit stays in the phone. */
private fun forget() {
    CookieManager.getInstance().removeAllCookies(null)
    CookieManager.getInstance().flush()
    WebStorage.getInstance().deleteAllData()
}

@SuppressLint("SetJavaScriptEnabled") // The sites need it, and the app exposes nothing to them.
private fun browser(
    context: Context,
    onPage: (url: String, busy: Boolean) -> Unit,
    onBlocked: () -> Unit,
    onDownload: (url: String, agent: String) -> Unit,
) =
    WebView(context).apply {
        settings.apply {
            javaScriptEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            cacheMode = WebSettings.LOAD_NO_CACHE
            setGeolocationEnabled(false)
        }
        webViewClient =
            object : WebViewClient() {
                override fun shouldOverrideUrlLoading(
                    view: WebView,
                    request: WebResourceRequest,
                ): Boolean {
                    val blocked = request.isForMainFrame && Site.of(request.url.toString()) == null
                    // An advertisement that tries to jump by itself is stopped in silence.
                    if (blocked && request.hasGesture()) onBlocked()
                    return blocked
                }

                /** Forms do not go through the check above. */
                override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
                    if (Site.of(url) == null) view.stopLoading() else onPage(url, true)
                }

                override fun onPageCommitVisible(view: WebView, url: String) =
                    view.evaluateJavascript(REMEMBER_LINK, null)

                override fun doUpdateVisitedHistory(view: WebView, url: String, reload: Boolean) {
                    if (url.endsWith("#google_vignette")) view.evaluateJavascript(FOLLOW_LINK, null)
                }

                override fun onPageFinished(view: WebView, url: String) {
                    if (Site.of(url) != null) onPage(url, false)
                }
            }
        setDownloadListener { url, agent, _, _, _ -> onDownload(url, agent) }
    }
