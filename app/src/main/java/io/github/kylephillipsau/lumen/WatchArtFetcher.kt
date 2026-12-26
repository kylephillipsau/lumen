package io.github.kylephillipsau.lumen

import android.content.ContentResolver
import android.net.Uri
import android.util.Log
import coil3.ImageLoader
import coil3.decode.DataSource
import coil3.decode.ImageSource
import coil3.fetch.Fetcher
import coil3.fetch.SourceFetchResult
import coil3.request.Options
import coil3.toAndroidUri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okio.Buffer
import java.io.IOException
import coil3.Uri as CoilUri

/**
 * Jellyfin's Watch Next art is a content URI. [openFile][android.content.ContentProvider.openFile]
 * returns a pipe and writes the WebP into it only after its own load finishes. Coil's
 * ImageDecoder needs a seekable file, so it closes that pipe early and the card stays blank.
 * Read until the provider closes the pipe, then let Coil decode the bytes.
 */
internal class WatchArtFetcher(
    private val uri: CoilUri,
    private val options: Options,
) : Fetcher {

    override suspend fun fetch(): SourceFetchResult {
        val androidUri = uri.toAndroidUri()
        val bytes = readFully(options.context.contentResolver, androidUri)
        return SourceFetchResult(
            source = ImageSource(Buffer().write(bytes), options.fileSystem),
            mimeType = "image/webp",
            dataSource = DataSource.DISK,
        )
    }

    class Factory : Fetcher.Factory<CoilUri> {
        override fun create(data: CoilUri, options: Options, imageLoader: ImageLoader): Fetcher? {
            if (data.scheme != ContentResolver.SCHEME_CONTENT) return null
            val authority = data.authority ?: return null
            if (!authority.endsWith(AUTHORITY_SUFFIX)) return null
            return WatchArtFetcher(data, options)
        }
    }

    private companion object {
        const val AUTHORITY_SUFFIX = ".integration.provider.ImageProvider"
        const val ATTEMPTS = 2
        const val RETRY_DELAY_MS = 400L

        /** Each open makes Jellyfin decode a full image. Keep that to a few at a time. */
        val pipes = Semaphore(2)

        private suspend fun readFully(resolver: ContentResolver, uri: Uri): ByteArray {
            var error: IOException? = null
            repeat(ATTEMPTS) { attempt ->
                val bytes = pipes.withPermit {
                    withContext(Dispatchers.IO) {
                        try {
                            resolver.openInputStream(uri)?.use { it.readBytes() }
                        } catch (e: IOException) {
                            error = e
                            null
                        }
                    }
                }
                if (bytes != null && bytes.isNotEmpty()) return bytes
                if (attempt == 0) delay(RETRY_DELAY_MS)
            }
            val failure = error ?: IOException("Empty watch image")
            Log.w("Lumen", "Watch art failed", failure)
            throw failure
        }
    }
}
