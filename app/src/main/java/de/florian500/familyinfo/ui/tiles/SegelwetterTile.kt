package de.florian500.familyinfo.ui.tiles

import android.annotation.SuppressLint
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import de.florian500.familyinfo.ui.theme.PanelBackground
import de.florian500.familyinfo.ui.theme.TextSecondary
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.LocalDateTime

private const val PAGE_URL = "https://superfloh247.github.io/Segelwetter/"

class SegelwetterTile : FamilyTile {
    override val id: String = "segelwetter"
    override val title: String = "Segelwetter"
    override val defaultVisible: Boolean = true

    @SuppressLint("SetJavaScriptEnabled")
    @Composable
    override fun render() {
        val context = LocalContext.current
        val webViewHolder = remember { arrayOfNulls<WebView>(1) }
        var errorVisible by remember { mutableStateOf(false) }
        val lifecycle = LocalLifecycleOwner.current.lifecycle

        DisposableEffect(lifecycle) {
            val observer = LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_PAUSE -> webViewHolder[0]?.onPause()
                    Lifecycle.Event.ON_RESUME -> webViewHolder[0]?.onResume()
                    else -> Unit
                }
            }
            lifecycle.addObserver(observer)
            onDispose { lifecycle.removeObserver(observer) }
        }

        // Sailing weather refreshes hourly: reload the page at :05 each hour.
        LaunchedEffect(Unit) {
            while (true) {
                val now = LocalDateTime.now()
                val nextFive = now.toLocalDate()
                    .atTime(now.toLocalTime().withMinute(5).withSecond(0).withNano(0))
                val target = if (nextFive <= now) nextFive.plusHours(1) else nextFive
                delay(Duration.between(now, target).toMillis())
                webViewHolder[0]?.loadUrl(PAGE_URL)
            }
        }

        Panel(modifier = Modifier.fillMaxSize(), title = title) {
            Box(modifier = Modifier.fillMaxSize()) {
                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).also { webViewHolder[0] = it }.apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            webViewClient = object : WebViewClient() {
                                override fun onPageFinished(view: WebView, url: String) {
                                    errorVisible = false
                                }
                                override fun onReceivedError(
                                    view: WebView,
                                    request: WebResourceRequest,
                                    error: WebResourceError,
                                ) {
                                    if (request.isForMainFrame) errorVisible = true
                                }
                            }
                            webChromeClient = object : WebChromeClient() {}
                            loadUrl(PAGE_URL)
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
                if (errorVisible) {
                    Box(
                        modifier = Modifier.fillMaxSize().background(PanelBackground),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "Seite nicht erreichbar – keine Verbindung?",
                            color = TextSecondary,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
    }
}
