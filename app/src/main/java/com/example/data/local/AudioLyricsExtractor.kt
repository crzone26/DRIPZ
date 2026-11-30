package com.example.data.local

import android.content.Context
import android.net.Uri
import java.nio.charset.Charset
import java.util.Locale

object AudioLyricsExtractor {

    private const val MAX_LYRICS_CHARS = 60_000

    fun readLyricsFile(context: Context, uri: Uri): String {
        val text = context.contentResolver.openInputStream(uri)?.use { input ->
            input.bufferedReader(Charsets.UTF_8).readText()
        }.orEmpty()
        return text.trim().take(MAX_LYRICS_CHARS)
    }

    fun extractEmbeddedLyrics(bytes: ByteArray): String {
        if (bytes.size < 16) return ""
        extractFromId3v2(bytes)?.let { if (it.isNotBlank()) return it.take(MAX_LYRICS_CHARS) }
        extractFromMp4(bytes)?.let { if (it.isNotBlank()) return it.take(MAX_LYRICS_CHARS) }
        extractFromFlacVorbis(bytes)?.let { if (it.isNotBlank()) return it.take(MAX_LYRICS_CHARS) }
        return ""
    }

    private fun extractFromId3v2(bytes: ByteArray): String? {
        if (bytes.size < 10) return null
        if (bytes[0] != 'I'.code.toByte() || bytes[1] != 'D'.code.toByte() || bytes[2] != '3'.code.toByte()) {
            return null
        }
        val majorVersion = bytes[3].toInt() and 0xFF
        val tagSize = syncSafeInt(bytes, 6)
        val tagEnd = (10 + tagSize).coerceAtMost(bytes.size)
        var pos = 10
        // Skip extended header if flag bit 6 is set
        if ((bytes[5].toInt() and 0x40) != 0 && pos + 4 <= tagEnd) {
            val extSize = if (majorVersion >= 4) syncSafeInt(bytes, pos) else bigEndianInt(bytes, pos)
            pos += extSize.coerceAtLeast(4)
        }

        var fallbackUslt: String? = null
        while (pos + 10 <= tagEnd) {
            val frameId = String(bytes, pos, 4, Charsets.ISO_8859_1)
            if (frameId.all { it == '\u0000' }) break
            val frameSize = if (majorVersion >= 4) syncSafeInt(bytes, pos + 4) else bigEndianInt(bytes, pos + 4)
            pos += 10
            if (frameSize <= 0 || pos + frameSize > tagEnd) break

            if (frameId == "SYLT") {
                val parsed = parseSyltFrame(bytes, pos, frameSize)
                if (!parsed.isNullOrBlank()) return parsed
            } else if (frameId == "USLT" && fallbackUslt == null) {
                fallbackUslt = parseUsltFrame(bytes, pos, frameSize)
            }
            pos += frameSize
        }
        return fallbackUslt
    }

    private fun parseUsltFrame(bytes: ByteArray, start: Int, size: Int): String? {
        if (size < 5) return null
        val encodingByte = bytes[start].toInt() and 0xFF
        val charset = id3Charset(encodingByte)
        val isUtf16 = encodingByte == 1 || encodingByte == 2
        // Skip 1 byte encoding + 3 bytes language
        var idx = start + 4
        val end = start + size
        idx = skipNullTerminated(bytes, idx, end, isUtf16)
        if (idx >= end) return null
        return String(bytes, idx, end - idx, charset).trim().takeIf { it.isNotBlank() }
    }

    private fun parseSyltFrame(bytes: ByteArray, start: Int, size: Int): String? {
        if (size < 7) return null
        val encodingByte = bytes[start].toInt() and 0xFF
        val charset = id3Charset(encodingByte)
        val isUtf16 = encodingByte == 1 || encodingByte == 2
        val timestampFormat = bytes[start + 4].toInt() and 0xFF
        // timestampFormat == 2 means milliseconds; 1 means MPEG frames (approx 26ms)
        var idx = start + 6
        val end = start + size
        idx = skipNullTerminated(bytes, idx, end, isUtf16)
        val out = StringBuilder()

        while (idx < end) {
            val textStart = idx
            val nextIdx = findTerminatorEnd(bytes, idx, end, isUtf16)
            val textEnd = if (isUtf16) (nextIdx - 2).coerceAtLeast(textStart) else (nextIdx - 1).coerceAtLeast(textStart)
            val segment = String(bytes, textStart, textEnd - textStart, charset)
                .replace("\r", "")
                .replace("\n", " ")
                .trim()
            if (nextIdx + 4 > end) break
            val rawTime = bigEndianInt(bytes, nextIdx).toLong() and 0xFFFFFFFFL
            val ms = if (timestampFormat == 2) rawTime else rawTime * 26L
            idx = nextIdx + 4
            if (segment.isNotBlank()) {
                val mins = ms / 60_000L
                val secs = (ms % 60_000L) / 1000L
                val centis = (ms % 1000L) / 10L
                out.append(String.format(Locale.US, "[%02d:%02d.%02d]%s\n", mins, secs, centis, segment))
            }
        }
        return out.toString().trim().takeIf { it.isNotBlank() }
    }

    private fun extractFromMp4(bytes: ByteArray): String? {
        if (bytes.size < 16) return null
        // Check 'ftyp' box header
        if (bytes[4] != 'f'.code.toByte() || bytes[5] != 't'.code.toByte() ||
            bytes[6] != 'y'.code.toByte() || bytes[7] != 'p'.code.toByte()
        ) {
            return null
        }
        val marker = byteArrayOf(0xA9.toByte(), 'l'.code.toByte(), 'y'.code.toByte(), 'r'.code.toByte())
        val lyrOffset = indexOfBytes(bytes, marker)
        if (lyrOffset < 4) return null
        val atomSize = bigEndianInt(bytes, lyrOffset - 4)
        val atomEnd = ((lyrOffset - 4) + atomSize).coerceAtMost(bytes.size)
        var cursor = lyrOffset + 4
        while (cursor + 16 <= atomEnd) {
            val subSize = bigEndianInt(bytes, cursor)
            if (subSize < 16 || cursor + subSize > atomEnd) break
            val subType = String(bytes, cursor + 4, 4, Charsets.ISO_8859_1)
            if (subType == "data") {
                val payloadStart = cursor + 16
                val payloadLen = subSize - 16
                if (payloadLen > 0) {
                    return String(bytes, payloadStart, payloadLen, Charsets.UTF_8)
                        .trim()
                        .takeIf { it.isNotBlank() }
                }
            }
            cursor += subSize
        }
        return null
    }

    private fun extractFromFlacVorbis(bytes: ByteArray): String? {
        val text = try {
            String(bytes, 0, bytes.size.coerceAtMost(256 * 1024), Charsets.UTF_8)
        } catch (_: Exception) {
            return null
        }
        val keys = listOf("SYNCEDLYRICS=", "LYRICS=", "UNSYNCEDLYRICS=")
        for (key in keys) {
            val idx = text.indexOf(key, ignoreCase = true)
            if (idx >= 4) {
                val len = littleEndianInt(bytes, idx - 4)
                val valStart = idx + key.length
                val valLen = len - key.length
                if (valLen in 1..MAX_LYRICS_CHARS && valStart + valLen <= bytes.size) {
                    return String(bytes, valStart, valLen, Charsets.UTF_8).trim()
                }
            }
        }
        return null
    }

    private fun id3Charset(encoding: Int): Charset = when (encoding) {
        1 -> Charsets.UTF_16
        2 -> Charsets.UTF_16BE
        3 -> Charsets.UTF_8
        else -> Charsets.ISO_8859_1
    }

    private fun skipNullTerminated(bytes: ByteArray, start: Int, end: Int, utf16: Boolean): Int {
        return findTerminatorEnd(bytes, start, end, utf16)
    }

    private fun findTerminatorEnd(bytes: ByteArray, start: Int, end: Int, utf16: Boolean): Int {
        var i = start
        if (utf16) {
            while (i + 1 < end) {
                if (bytes[i].toInt() == 0 && bytes[i + 1].toInt() == 0) {
                    return i + 2
                }
                i += 2
            }
            return end
        } else {
            while (i < end) {
                if (bytes[i].toInt() == 0) {
                    return i + 1
                }
                i++
            }
            return end
        }
    }

    private fun syncSafeInt(bytes: ByteArray, offset: Int): Int {
        return ((bytes[offset].toInt() and 0x7F) shl 21) or
            ((bytes[offset + 1].toInt() and 0x7F) shl 14) or
            ((bytes[offset + 2].toInt() and 0x7F) shl 7) or
            (bytes[offset + 3].toInt() and 0x7F)
    }

    private fun bigEndianInt(bytes: ByteArray, offset: Int): Int {
        return ((bytes[offset].toInt() and 0xFF) shl 24) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 8) or
            (bytes[offset + 3].toInt() and 0xFF)
    }

    private fun littleEndianInt(bytes: ByteArray, offset: Int): Int {
        return (bytes[offset].toInt() and 0xFF) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 8) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 3].toInt() and 0xFF) shl 24)
    }

    private fun indexOfBytes(haystack: ByteArray, needle: ByteArray): Int {
        val limit = (haystack.size - needle.size).coerceAtMost(512 * 1024)
        for (i in 0..limit) {
            var match = true
            for (j in needle.indices) {
                if (haystack[i + j] != needle[j]) {
                    match = false
                    break
                }
            }
            if (match) return i
        }
        return -1
    }
}
