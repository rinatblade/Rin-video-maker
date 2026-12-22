package com.rin.videomaker

import android.content.ContentValues
import android.content.Context
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import java.io.File
import java.io.FileInputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Journal of what the app did, plus checks of the phone's codecs and of a saved video. */
object Diag {
    private var file: File? = null
    private val time = SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US)

    @Synchronized fun init(c: Context) {
        if (file != null) return
        file = File(c.applicationContext.filesDir, "diag.log")
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            log("CRASH in ${t.name}: ${Log.getStackTraceString(e)}")
            previous?.uncaughtException(t, e)
        }
    }

    @Synchronized fun log(msg: String) {
        Log.i("RinVM", msg)
        val f = file ?: return
        try {
            if (f.length() > 300_000) f.writeText(f.readText().takeLast(150_000))
            f.appendText("${time.format(Date())}  $msg\n")
        } catch (e: Exception) { }
    }

    @Synchronized fun clear() { file?.delete() }

    @Synchronized private fun journal(): String = try { file?.readText() ?: "" } catch (e: Exception) { "" }

    fun device(c: Context): String {
        val v = try { c.packageManager.getPackageInfo(c.packageName, 0).versionName } catch (e: Exception) { "?" }
        return "Rin-video maker $v\n${Build.MANUFACTURER} ${Build.MODEL} (${Build.DEVICE}), Android ${Build.VERSION.RELEASE} / SDK ${Build.VERSION.SDK_INT}\n"
    }

    /** What the phone's video encoders and decoders can do. */
    fun codecs(): String {
        val sb = StringBuilder()
        for (mime in listOf(MediaFormat.MIMETYPE_VIDEO_AVC, MediaFormat.MIMETYPE_VIDEO_HEVC)) {
            for (info in MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos) {
                if (!info.supportedTypes.any { it.equals(mime, true) }) continue
                try {
                    val caps = info.getCapabilitiesForType(mime)
                    val vc = caps.videoCapabilities
                    val top = caps.profileLevels.maxByOrNull { it.level }
                    fun fps(w: Int, h: Int) = try { vc.getSupportedFrameRatesFor(w, h).upper.toInt().toString() } catch (e: Exception) { "-" }
                    sb.append("${if (info.isEncoder) "кодировщик" else "декодер"} $mime ${info.name}" +
                        "${if (info.isHardwareAccelerated) " [hw]" else " [sw]"}: до ${vc.supportedWidths.upper}×${vc.supportedHeights.upper}, " +
                        "${vc.bitrateRange.upper / 1_000_000} Мбит/с, кадров 1080p=${fps(1920, 1080)} 4K=${fps(3840, 2160)}, " +
                        "макс. уровень ${top?.level}\n")
                } catch (e: Exception) { sb.append("${info.name}: ошибка ${e.message}\n") }
            }
        }
        return sb.toString()
    }

    /** Container layout: where the moov box is, which brand; helps to find files that players refuse. */
    private fun boxes(c: Context, uri: Uri): String {
        val sb = StringBuilder()
        try {
            c.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                FileInputStream(pfd.fileDescriptor).channel.use { ch ->
                    var pos = 0L
                    val size = ch.size()
                    val head = java.nio.ByteBuffer.allocate(16)
                    var n = 0
                    while (pos + 8 <= size && n++ < 12) {
                        head.clear(); ch.read(head, pos); head.flip()
                        var len = head.int.toLong() and 0xffffffffL
                        val type = ByteArray(4).also { head.get(it) }.toString(Charsets.ISO_8859_1)
                        if (len == 1L) { head.clear(); ch.read(head, pos + 8); head.flip(); len = head.long }
                        if (len == 0L) len = size - pos
                        sb.append("$type($len) ")
                        if (type == "ftyp") {
                            val b = java.nio.ByteBuffer.allocate(8); ch.read(b, pos + 8); sb.append("[${String(b.array(), 0, 4, Charsets.ISO_8859_1)}] ")
                        }
                        if (len < 8) break
                        pos += len
                    }
                }
            }
        } catch (e: Exception) { sb.append("ошибка чтения: ${e.message}") }
        return sb.toString()
    }

    /** Looks at a finished video the way a TV player would, and says what could be wrong. */
    fun analyze(c: Context, uri: Uri): String {
        val sb = StringBuilder("Файл: $uri\n")
        try {
            sb.append("Контейнер: ${boxes(c, uri)}\n")
            val ex = MediaExtractor()
            try {
                ex.setDataSource(c, uri, null)
                for (i in 0 until ex.trackCount) {
                    val f = ex.getTrackFormat(i)
                    sb.append("Дорожка $i: $f\n")
                    val mime = f.getString(MediaFormat.KEY_MIME) ?: continue
                    if (mime.startsWith("video/")) {
                        val dec = MediaCodecList(MediaCodecList.REGULAR_CODECS).findDecoderForFormat(f)
                        sb.append("  декодер на этом телефоне: ${dec ?: "НЕТ"}\n")
                        if (f.containsKey(MediaFormat.KEY_PROFILE)) sb.append("  профиль=${f.getInteger(MediaFormat.KEY_PROFILE)} уровень=${if (f.containsKey(MediaFormat.KEY_LEVEL)) f.getInteger(MediaFormat.KEY_LEVEL) else -1}\n")
                    }
                }
            } finally { ex.release() }
            val r = MediaMetadataRetriever()
            try {
                r.setDataSource(c, uri)
                fun k(n: Int) = r.extractMetadata(n) ?: "-"
                sb.append("Длительность ${k(MediaMetadataRetriever.METADATA_KEY_DURATION)} мс, ${k(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)}×${k(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)}, " +
                    "поворот ${k(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)}, битрейт ${k(MediaMetadataRetriever.METADATA_KEY_BITRATE)}\n")
                sb.append("Первый кадр читается: ${r.getFrameAtTime(0) != null}\n")
            } finally { r.release() }
            c.contentResolver.openFileDescriptor(uri, "r")?.use { sb.append("Размер: ${it.statSize / 1024} КБ\n") }
        } catch (e: Throwable) { sb.append("НЕ УДАЛОСЬ РАЗОБРАТЬ ФАЙЛ: ${Log.getStackTraceString(e)}\n") }
        return sb.toString()
    }

    /** Everything in one text: for copying or sending. */
    fun report(c: Context, last: Uri? = null): String {
        val sb = StringBuilder(device(c)).append("\n== Кодеки телефона ==\n").append(codecs())
        if (last != null) sb.append("\n== Последний готовый файл ==\n").append(analyze(c, last))
        sb.append("\n== Журнал ==\n").append(journal().takeLast(60_000))
        return sb.toString()
    }

    fun saveToDownloads(c: Context, text: String): Uri? {
        val v = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, "Rin-video-maker-log.txt")
            put(MediaStore.Downloads.MIME_TYPE, "text/plain")
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
        }
        val uri = c.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v) ?: return null
        c.contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray()) }
        return uri
    }
}
