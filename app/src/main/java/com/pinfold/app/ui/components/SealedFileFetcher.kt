package com.pinfold.app.ui.components

import coil3.ImageLoader
import coil3.decode.DataSource
import coil3.decode.ImageSource
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.SourceFetchResult
import coil3.request.Options
import com.pinfold.app.network.image.EncryptedMedia
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okio.Buffer
import okio.FileSystem
import java.io.File

/** A media file whose bytes are sealed at rest; the fetcher decrypts before Coil decodes. */
data class SealedFile(val file: File)

class SealedFileFetcher(private val file: File) : Fetcher {
    override suspend fun fetch(): FetchResult? {
        val bytes = withContext(Dispatchers.IO) { EncryptedMedia.read(file) } ?: return null
        return SourceFetchResult(
            source = ImageSource(Buffer().write(bytes), FileSystem.SYSTEM),
            mimeType = null,
            dataSource = DataSource.DISK,
        )
    }

    class Factory : Fetcher.Factory<SealedFile> {
        override fun create(data: SealedFile, options: Options, imageLoader: ImageLoader): Fetcher =
            SealedFileFetcher(data.file)
    }
}
