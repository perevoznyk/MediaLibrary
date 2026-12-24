package eu.belgium.valeriya.book

import coil3.ImageLoader
import coil3.decode.DataSource
import coil3.decode.ImageSource
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.SourceFetchResult
import coil3.key.Keyer
import coil3.request.Options
import eu.belgium.valeriya.book.data.CoverStore
import okio.FileSystem
import okio.Path.Companion.toOkioPath

/** Image request for the cover of a library item, which is stored for good once downloaded. */
data class LibraryCover(val url: String)

object CoverKeyer : Keyer<LibraryCover> {
    override fun key(data: LibraryCover, options: Options) = "cover:${data.url}"
}

class CoverFetcher(private val url: String, private val store: CoverStore) : Fetcher {
    override suspend fun fetch(): FetchResult = SourceFetchResult(
        source = ImageSource(store.fetch(url).toOkioPath(), FileSystem.SYSTEM),
        mimeType = null,
        dataSource = DataSource.DISK,
    )

    class Factory(private val store: CoverStore) : Fetcher.Factory<LibraryCover> {
        override fun create(data: LibraryCover, options: Options, imageLoader: ImageLoader) = CoverFetcher(data.url, store)
    }
}
