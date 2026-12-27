package me.rerere.rikkahub.ui.pages.zero

import android.annotation.SuppressLint
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import me.rerere.rikkahub.utils.writeClipboardText

private const val PERCHANCE = "https://perchance.org/ai-text-to-image-generator"

/**
 * Perchance has no API for apps, so this is simply its page: the user pastes the description, makes the
 * picture there, and holds it to put it in the chat. Nothing on the page is pressed or read for them.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun PerchanceDialog(description: String, onDismiss: () -> Unit, onPicture: (String?) -> Unit) = Dialog(
    onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false),
) {
    val context = LocalContext.current
    val picked by rememberUpdatedState(onPicture)
    var page by remember { mutableStateOf<WebView?>(null) }
    LaunchedEffect(description) { context.writeClipboardText(description) }
    BackHandler { page?.takeIf { it.canGoBack() }?.goBack() ?: onDismiss() }
    Column(Modifier.fillMaxSize().background(zero.background)) {
        ZeroTopBar("Perchance", onDismiss)
        ZText(
            "The photo's description is copied. Paste it, press generate, then hold the picture you like to send it to the chat.",
            14.sp, color = zero.secondary, maxLines = 4, modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 10.dp),
        )
        AndroidView(
            modifier = Modifier.fillMaxWidth().weight(1f),
            factory = { ctx ->
                WebView(ctx).apply {
                    page = this
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = request.url.scheme != "https"
                    }
                    setOnLongClickListener {
                        val hit = hitTestResult
                        val image = hit.type == WebView.HitTestResult.IMAGE_TYPE || hit.type == WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE
                        if (image) picked(hit.extra?.takeIf { it.startsWith("data:image/") || it.startsWith("https://") })
                        image
                    }
                    loadUrl(PERCHANCE)
                }
            },
            onRelease = { page = null; it.destroy() },
        )
    }
}
