package io.github.kylephillipsau.lumen

import android.content.ContentResolver
import android.net.Uri
import android.util.Log
import coil3.ImageLoader
import coil3.decode.DataSource
import coil3.decode.ImageSource
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.SourceFetchResult
import coil3.request.Options
import coil3.size.Dimension
import coil3.toAndroidUri
import coil3.toUri
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okio.Buffer
import java.io.IOException
import coil3.Uri as CoilUri

/**
 * Jellyfin's art is a content URI, with the picture's address on the server inside it.
 *
 * Opening the URI makes Jellyfin's app download the original, decode it and encode it again at
 * full size, which takes seconds for each poster. So the server is asked first, for a picture
 * of the size on screen. Coil keeps those on disk.
 *
 * If that fails, the app is asked. [openFile][android.content.ContentProvider.openFile] returns
 * a pipe and writes the WebP into it only after its own load finishes. Coil's ImageDecoder needs
 * a seekable file, so it closes that pipe early and the card stays blank. Read until the provider
 * closes the pipe, then let Coil decode the bytes.
 */
internal class WatchArtFetcher(
    private val uri: CoilUri,
    private val options: Options,
    private val fromServer: Fetcher?,
) : Fetcher {

    override suspend fun fetch(): FetchResult = serverArt() ?: appArt()

    private suspend fun serverArt(): FetchResult? = try {
        fromServer?.fetch()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        // The address stays out of the log.
        Log.w("Lumen", "No art from the server, asking the app")
        null
    }

    private suspend fun appArt(): SourceFetchResult {
        val androidUri = uri.toAndroidUri()
        val bytes = readFully(options.context.contentResolver, androidUri)
        return SourceFetchResult(
            source = ImageSource(Buffer().write(bytes), options.fileSystem),
            mimeType = "image/webp",
            dataSource = DataSource.DISK,
        )
    }

    class Factory(private val network: Fetcher.Factory<CoilUri>) : Fetcher.Factory<CoilUri> {
        override fun create(data: CoilUri, options: Options, imageLoader: ImageLoader): Fetcher? {
            if (data.scheme != ContentResolver.SCHEME_CONTENT) return null
            val authority = data.authority ?: return null
            if (!authority.endsWith(AUTHORITY_SUFFIX)) return null
            val width = (options.size.width as? Dimension.Pixels)?.px
            val height = (options.size.height as? Dimension.Pixels)?.px
            val address = data.toAndroidUri().getQueryParameter(SOURCE)
                ?.let { sizedArtAddress(it, maxOf(width ?: 0, height ?: 0)) }
            val fromServer = address?.let { network.create(it.toUri(), options, imageLoader) }
            return WatchArtFetcher(data, options, fromServer)
        }
    }

    private companion object {
        const val AUTHORITY_SUFFIX = ".integration.provider.ImageProvider"
        const val SOURCE = "src"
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

/**
 * A Jellyfin picture's address, asking for one no wider than [pixels]. The longer side of the
 * card is used, so a wide picture still fills a tall card. Null if it isn't on a server.
 */
internal fun sizedArtAddress(source: String, pixels: Int): String? {
    val url = source.toHttpUrlOrNull() ?: return null
    if (pixels <= 0 || "Images" !in url.pathSegments) return null
    return url.newBuilder()
        .setQueryParameter("maxWidth", pixels.toString())
        .setQueryParameter("quality", "90")
        .build()
        .toString()
}
