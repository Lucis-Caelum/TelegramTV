@file:OptIn(UnstableApi::class)

package dev.teletv

import android.net.Uri
import android.os.SystemClock
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSourceException
import androidx.media3.datasource.DataSpec
import org.drinkless.tdlib.TdApi
import java.io.IOException
import java.io.InterruptedIOException
import kotlin.math.min

/**
 * Bounded, seekable stream from Telegram through TDLib.
 *
 * TDLib stores downloaded bytes in its file cache. Each request is limited to a fixed window;
 * reaching the window limit cancels that range automatically. When the player closes, the
 * outstanding transfer is cancelled and the temporary TDLib cache entry is evicted unless
 * the user separately requested an offline download.
 *
 * This is not a diskless HTTP stream: TDLib's ReadFilePart reads from its local file cache.
 * The application keeps only a bounded working window and removes stream-only files afterwards.
 */
class TdDataSource(
    private val td: Td,
    private val displayName: String
) : BaseDataSource(true) {

    private companion object {
        const val STREAM_WINDOW_BYTES = 16L * 1024L * 1024L
        const val READ_CHUNK_BYTES = 256L * 1024L
        const val WAIT_TIMEOUT_MS = 120_000L
        const val POLL_INTERVAL_MS = 40L
    }

    private var uri: Uri? = null
    private var fileId = 0
    private var position = 0L
    private var fileSize = 0L
    private var remaining = 0L
    private var windowEnd = 0L
    private var opened = false
    private var streamRegistered = false

    override fun open(dataSpec: DataSpec): Long {
        uri = dataSpec.uri
        transferInitializing(dataSpec)

        fileId = dataSpec.uri.lastPathSegment?.toIntOrNull()
            ?: throw IOException("Неверный адрес файла")

        try {
            val info = td.requestBlocking(TdApi.GetFile(fileId))
            fileSize = maxOf(info.size, info.expectedSize)
            if (fileSize <= 0L) throw IOException("Неизвестен размер файла")

            position = dataSpec.position.coerceAtLeast(0L)
            if (position >= fileSize) {
                throw DataSourceException(PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE)
            }

            val maxLen = fileSize - position
            remaining = if (dataSpec.length != C.LENGTH_UNSET.toLong()) {
                min(dataSpec.length, maxLen)
            } else {
                maxLen
            }

            td.beginVideoStream(fileId, displayName, fileSize)
            streamRegistered = true

            // Reuse a complete local copy only if it was explicitly saved by the user.
            // Otherwise begin from the requested byte range.
            val alreadyComplete = info.local?.isDownloadingCompleted == true
            if (!alreadyComplete && !td.isExplicitDownload(fileId)) startWindow(position)

            opened = true
            transferStarted(dataSpec)
            return remaining
        } catch (error: Exception) {
            if (streamRegistered) {
                td.endVideoStream(fileId)
                streamRegistered = false
            }
            throw if (error is IOException) error else IOException(error.message ?: "Не удалось открыть поток", error)
        }
    }

    private fun startWindow(from: Long) {
        if (from >= fileSize) return
        val limit = min(STREAM_WINDOW_BYTES, fileSize - from)
        td.requestStreamRange(fileId, from, limit)
        windowEnd = from + limit
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (remaining <= 0L) return C.RESULT_END_OF_INPUT

        val wanted = min(min(length.toLong(), remaining), READ_CHUNK_BYTES).toInt()
        val readable = waitForReadableBytes(wanted)

        val part = td.requestBlocking(TdApi.ReadFilePart().apply {
            fileId = this@TdDataSource.fileId
            this.offset = position
            count = readable.toLong()
        })
        val data = part.data
        if (data.isEmpty()) throw IOException("Telegram пока не отдал данные для воспроизведения")

        System.arraycopy(data, 0, buffer, offset, data.size)
        position += data.size
        remaining -= data.size
        bytesTransferred(data.size)
        td.reportStreamRead(fileId, data.size)
        if (position >= windowEnd && remaining > 0L && !td.isExplicitDownload(fileId)) {
            td.evictStreamWindow(fileId)
            windowEnd = position
        }
        return data.size
    }

    private fun waitForReadableBytes(wanted: Int): Int {
        val deadline = SystemClock.elapsedRealtime() + WAIT_TIMEOUT_MS

        while (true) {
            val local = td.requestBlocking(TdApi.GetFile(fileId)).local
                ?: throw IOException("TDLib не вернул состояние локального файла")

            if (local.isDownloadingCompleted) {
                val available = fileSize - position
                if (available > 0L) return min(wanted.toLong(), available).toInt()
            }

            val windowStart = local.downloadOffset
            val windowEnd = windowStart + local.downloadedPrefixSize
            if (position >= windowStart && position < windowEnd) {
                return min(wanted.toLong(), windowEnd - position).toInt()
            }

            // Once the current bounded range is complete, request the next one at the exact
            // byte position the decoder needs. Never use limit=0 for streaming.
            if (!local.isDownloadingActive && !local.isDownloadingCompleted &&
                !td.isExplicitDownload(fileId)) {
                startWindow(position)
            }

            if (SystemClock.elapsedRealtime() >= deadline) {
                throw IOException("Telegram не успел подготовить следующий фрагмент видео")
            }

            try {
                Thread.sleep(POLL_INTERVAL_MS)
            } catch (error: InterruptedException) {
                Thread.currentThread().interrupt()
                throw InterruptedIOException("Ожидание потока прервано")
            }
        }
    }

    override fun getUri(): Uri? = uri

    override fun close() {
        uri = null
        if (opened) {
            opened = false
            transferEnded()
        }
        if (streamRegistered) {
            streamRegistered = false
            td.endVideoStream(fileId)
        }
        fileId = 0
        position = 0L
        fileSize = 0L
        remaining = 0L
        windowEnd = 0L
    }
}
