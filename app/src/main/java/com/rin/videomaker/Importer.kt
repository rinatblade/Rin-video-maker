package com.rin.videomaker

import android.content.Context
import android.graphics.ImageDecoder
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log

/** Reads the properties of a picked file. */
object Importer {
    private fun name(c: Context, uri: Uri): String = try {
        c.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }
    } catch (e: Exception) { null } ?: uri.lastPathSegment ?: "файл"

    private fun isVideo(c: Context, uri: Uri): Boolean {
        val type = c.contentResolver.getType(uri)
        if (type != null) return type.startsWith("video")
        return name(c, uri).substringAfterLast('.').lowercase() in setOf("mp4", "mov", "m4v", "mkv", "webm", "3gp", "avi", "ts")
    }

    fun clip(c: Context, uri: Uri): Clip? = try {
        val clip = Clip(uri = uri.toString(), isVideo = isVideo(c, uri))
        if (clip.isVideo) {
            val ex = MediaExtractor()
            try {
                ex.setDataSource(c, uri, null)
                val f = (0 until ex.trackCount).map { ex.getTrackFormat(it) }
                    .first { it.getString(MediaFormat.KEY_MIME)!!.startsWith("video/") }
                clip.width = f.getInteger(MediaFormat.KEY_WIDTH)
                clip.height = f.getInteger(MediaFormat.KEY_HEIGHT)
                if (f.containsKey(MediaFormat.KEY_FRAME_RATE)) clip.fps =
                    try { f.getInteger(MediaFormat.KEY_FRAME_RATE) } catch (e: ClassCastException) { f.getFloat(MediaFormat.KEY_FRAME_RATE).toInt() }
                // fail now rather than at export time if the phone cannot decode this file
                android.media.MediaCodecList(android.media.MediaCodecList.REGULAR_CODECS).codecInfos
                    .first { info -> !info.isEncoder && info.supportedTypes.any { it.equals(f.getString(MediaFormat.KEY_MIME), true) } }
            } finally { ex.release() }
            val r = MediaMetadataRetriever()
            r.setDataSource(c, uri)
            clip.rotation = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            clip.sourceMs = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0
            r.release()
            require(clip.sourceMs > 0)
            clip.trimEndMs = clip.sourceMs
        } else {
            // ImageDecoder applies the EXIF rotation itself
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(c.contentResolver, uri)) { d, info, _ ->
                clip.width = info.size.width; clip.height = info.size.height
                d.setTargetSize(16, 16)
            }.recycle()
        }
        clip
    } catch (e: Throwable) {
        Log.e("RinVM", "import $uri", e)
        null
    }

    fun track(c: Context, uri: Uri): Track? = try {
        val r = MediaMetadataRetriever()
        r.setDataSource(c, uri)
        val ms = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0
        r.release()
        if (ms > 0) Track(uri.toString(), name(c, uri), ms) else null
    } catch (e: Throwable) {
        Log.e("RinVM", "music $uri", e)
        null
    }
}
