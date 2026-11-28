@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package org.rustygnome.pickelhaube.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSData
import platform.Foundation.NSURL
import platform.Foundation.dataWithContentsOfURL
import platform.Foundation.writeToURL
import platform.UIKit.UIDocumentPickerDelegateProtocol
import platform.UIKit.UIDocumentPickerViewController
import platform.UniformTypeIdentifiers.UTTypeData
import platform.UniformTypeIdentifiers.UTTypeFolder
import platform.UniformTypeIdentifiers.UTTypeJSON
import platform.UniformTypeIdentifiers.UTTypeText
import platform.darwin.NSObject

/**
 * A file the user chose in the Files app: [url] lies outside the app, reached only while its access
 * is asked for ("security scoped"); [scope] is what to ask it of – the folder chosen for a new file.
 */
private class PickedFile(private val url: NSURL, private val scope: NSURL = url) : FileRef {

    private inline fun <T> accessing(block: () -> T): T {
        val granted = scope.startAccessingSecurityScopedResource()
        try {
            return block()
        } finally {
            if (granted) scope.stopAccessingSecurityScopedResource()
        }
    }

    override fun readBytes(limit: Int): ByteArray = accessing {
        val data = NSData.dataWithContentsOfURL(url) ?: throw FileException("Not readable: ${url.lastPathComponent}")
        data.toByteArray().let { if (it.size > limit) it.copyOf(limit) else it }
    }

    override fun writeText(text: String) = accessing {
        if (!text.encodeToByteArray().toNSData().writeToURL(url, atomically = true)) {
            throw FileException("Not writable: ${url.lastPathComponent}")
        }
    }
}

/** Answers the Files app's picker: the URL chosen, or none. */
private class PickerDelegate : NSObject(), UIDocumentPickerDelegateProtocol {
    var onPicked: (NSURL?) -> Unit = {}

    override fun documentPicker(controller: UIDocumentPickerViewController, didPickDocumentsAtURLs: List<*>) {
        onPicked(didPickDocumentsAtURLs.firstOrNull() as? NSURL)
    }

    override fun documentPickerWasCancelled(controller: UIDocumentPickerViewController) {
        onPicked(null)
    }
}

private fun present(picker: UIDocumentPickerViewController, delegate: PickerDelegate) {
    picker.delegate = delegate
    IosPlatform.topViewController()?.presentViewController(picker, animated = true, completion = null)
        ?: delegate.onPicked(null)
}

/**
 * Where a new file goes: iOS' picker cannot save a file that does not exist yet, so a folder is
 * chosen, and the file is written into it under the name suggested.
 */
@Composable
internal fun rememberSaveFile(onChosen: (FileRef?) -> Unit): (String) -> Unit {
    val delegate = remember { PickerDelegate() }
    return { name ->
        delegate.onPicked = { folder -> onChosen(folder?.let { PickedFile(it.URLByAppendingPathComponent(name)!!, scope = it) }) }
        present(UIDocumentPickerViewController(forOpeningContentTypes = listOf(UTTypeFolder)), delegate)
    }
}

/** A settings file to read, chosen in the Files app. */
@Composable
internal fun rememberPickFile(onChosen: (FileRef?) -> Unit): () -> Unit {
    val delegate = remember { PickerDelegate() }
    return {
        delegate.onPicked = { url -> onChosen(url?.let(::PickedFile)) }
        // Not every app names its JSON files as such: text and any data are offered too, the content decides.
        present(UIDocumentPickerViewController(forOpeningContentTypes = listOf(UTTypeJSON, UTTypeText, UTTypeData)), delegate)
    }
}
