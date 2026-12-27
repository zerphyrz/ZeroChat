package me.rerere.rikkahub.ui.pages.zero

import android.app.Application
import android.content.ClipDescription
import android.net.Uri
import android.view.View
import android.view.inputmethod.BaseInputConnection
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputContentInfo
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class ImagePasteTest {
    @Test
    fun keyboardPicturesArriveInTheChat() {
        val view = View(ApplicationProvider.getApplicationContext())
        val info = EditorInfo()
        val received = mutableListOf<Uri>()
        val connection = acceptImages(BaseInputConnection(view, true), info) { uri, done -> received += uri; done() }
        val picture = Uri.parse("content://keyboard/clip.png")

        assertArrayEquals(arrayOf("image/*"), info.contentMimeTypes)
        assertTrue(connection.commitContent(InputContentInfo(picture, ClipDescription("clip", arrayOf("image/png"))), 0, null))
        assertEquals(listOf(picture), received)
    }
}
