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
 * Источник данных для ExoPlayer поверх TDLib.
 *
 * Как это работает: при открытии (и при каждой перемотке) просим TDLib качать файл с нужного
 * смещения до конца на максимальной скорости. Плеер читает уже скачанные куски через
 * ReadFilePart. Недостающее ждём короткими паузами. Благодаря этому видео стартует сразу,
 * а перемотка не требует скачивать файл целиком.
 */
class TdDataSource(private val td: Td) : BaseDataSource(true) {

    private var uri: Uri? = null
    private var fileId = 0
    private var position = 0L
    private var fileSize = 0L
    private var remaining = 0L
    private var opened = false

    override fun open(dataSpec: DataSpec): Long {
        uri = dataSpec.uri
        transferInitializing(dataSpec)
        fileId = dataSpec.uri.lastPathSegment?.toIntOrNull() ?: throw IOException("Неверный адрес файла")

        val info = td.requestBlocking(TdApi.GetFile(fileId))
        fileSize = maxOf(info.size, info.expectedSize)
        if (fileSize <= 0L) throw IOException("Неизвестен размер файла")

        position = dataSpec.position
        if (position >= fileSize) {
            throw DataSourceException(PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE)
        }
        val maxLen = fileSize - position
        remaining = if (dataSpec.length != C.LENGTH_UNSET.toLong()) min(dataSpec.length, maxLen) else maxLen

        startDownload(position)
        opened = true
        transferStarted(dataSpec)
        return remaining
    }

    private fun startDownload(from: Long) {
        val id = fileId
        td.requestBlocking(TdApi.DownloadFile().apply {
            fileId = id
            priority = 32
            offset = from
            limit = 0
            synchronous = false
        })
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (remaining <= 0L) return C.RESULT_END_OF_INPUT

        val want = min(min(length.toLong(), remaining), 512L * 1024).toInt()
        val n = waitForData(want)

        val id = fileId
        val from = position
        val part = td.requestBlocking(TdApi.ReadFilePart().apply {
            fileId = id
            this.offset = from
            count = n.toLong()
        })
        val data = part.data
        if (data.isEmpty()) throw IOException("TDLib вернул пустой кусок")

        System.arraycopy(data, 0, buffer, offset, data.size)
        position += data.size
        remaining -= data.size
        bytesTransferred(data.size)
        return data.size
    }

    /** Ждём, пока TDLib докачает данные с текущей позиции, и возвращаем, сколько можно читать. */
    private fun waitForData(want: Int): Int {
        val deadline = SystemClock.elapsedRealtime() + 90_000
        var lastKick = 0L
        while (true) {
            val local = td.requestBlocking(TdApi.GetFile(fileId)).local
            val end = when {
                local.isDownloadingCompleted -> fileSize
                position >= local.downloadOffset &&
                    position < local.downloadOffset + local.downloadedPrefixSize ->
                    local.downloadOffset + local.downloadedPrefixSize
                else -> 0L
            }
            if (end > position) return min(want.toLong(), end - position).toInt()

            val now = SystemClock.elapsedRealtime()
            if (!local.isDownloadingActive && now - lastKick > 1_000) {
                startDownload(position)
                lastKick = now
            }
            if (now > deadline) throw IOException("Не удалось дождаться данных от Telegram")
            try {
                Thread.sleep(30)
            } catch (e: InterruptedException) {
                Thread.currentThread().interrupt()
                throw InterruptedIOException()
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
        // Загрузку не отменяем: пусть TDLib качает дальше на диск, это ускоряет просмотр.
        // Файл удаляется при выходе из плеера (Td.discard).
    }
}
