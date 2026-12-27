package me.rerere.rikkahub.ui.pages.zero

import android.net.Uri
import android.os.Build
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.PlatformTextInputInterceptor
import androidx.compose.ui.platform.PlatformTextInputMethodRequest
import androidx.core.view.inputmethod.EditorInfoCompat
import androidx.core.view.inputmethod.InputConnectionCompat

/**
 * Lets the keyboard insert pictures, GIFs and stickers into the text field in [content].
 *
 * @param onImage gets the picture and a callback for when it has been copied, which ends the access to it.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun ImagePaste(onImage: (Uri, () -> Unit) -> Unit, content: @Composable () -> Unit) {
    val receive by rememberUpdatedState(onImage)
    val interceptor = remember {
        PlatformTextInputInterceptor { request, next ->
            next.startInputMethod(PlatformTextInputMethodRequest { info ->
                acceptImages(request.createInputConnection(info), info) { uri, done -> receive(uri, done) }
            })
        }
    }
    InterceptPlatformTextInput(interceptor, content)
}

@Suppress("DEPRECATION") // The replacement needs a View that handles content itself.
internal fun acceptImages(connection: InputConnection, info: EditorInfo, onImage: (Uri, () -> Unit) -> Unit): InputConnection {
    EditorInfoCompat.setContentMimeTypes(info, arrayOf("image/*"))
    return InputConnectionCompat.createWrapper(connection, info) { picture, flags, _ ->
        val needsGrant = flags and InputConnectionCompat.INPUT_CONTENT_GRANT_READ_URI_PERMISSION != 0
        val granted = Build.VERSION.SDK_INT < 25 || !needsGrant || runCatching { picture.requestPermission() }.isSuccess
        if (granted) onImage(picture.contentUri) { if (needsGrant) picture.releasePermission() }
        granted
    }
}
