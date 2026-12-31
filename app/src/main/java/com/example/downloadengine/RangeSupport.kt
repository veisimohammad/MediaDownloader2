package com.example.downloadengine

data class ByteRange(
    val index: Int,
    val start: Long,
    val end: Long
) {
    val expectedLength: Long get() = (end - start) + 1L
}

data class ParsedContentRange(
    val start: Long,
    val end: Long,
    val totalLength: Long?
)

object RangeSupport {
    /**
     * Parses HTTP Content-Range header of format "bytes START-END/TOTAL" or unknown total length.
     */
    fun parseContentRange(header: String?): ParsedContentRange? {
        if (header.isNullOrBlank()) return null
        val match = Regex("""^\s*bytes\s+(\d+)-(\d+)/(\d+|\*)\s*$""", RegexOption.IGNORE_CASE)
            .matchEntire(header) ?: return null
        val start = match.groupValues[1].toLongOrNull() ?: return null
        val end = match.groupValues[2].toLongOrNull() ?: return null
        if (end < start) return null
        val totalRaw = match.groupValues[3]
        val total = if (totalRaw == "*") null else totalRaw.toLongOrNull()
        if (total != null && end >= total) return null
        return ParsedContentRange(start, end, total)
    }

    /**
     * Strictly validates that an HTTP 206 response honors the requested starting offset.
     */
    fun isValidPartialResponse(
        httpCode: Int,
        contentRangeHeader: String?,
        requestedStart: Long,
        requestedEnd: Long? = null
    ): Boolean {
        if (httpCode != 206) return false
        val parsed = parseContentRange(contentRangeHeader) ?: return false
        if (parsed.start != requestedStart) return false
        if (requestedEnd != null && parsed.end > requestedEnd) return false
        return true
    }

    /**
     * Splits a known file length into contiguous, non-overlapping byte ranges.
     */
    fun planSegments(totalBytes: Long, desiredSegments: Int): List<ByteRange> {
        if (totalBytes <= 0L) return emptyList()
        val count = desiredSegments.coerceIn(1, 8).coerceAtMost(totalBytes.toInt().coerceAtLeast(1))
        if (count == 1) {
            return listOf(ByteRange(index = 0, start = 0L, end = totalBytes - 1L))
        }
        val baseSize = totalBytes / count
        val remainder = totalBytes % count
        val ranges = ArrayList<ByteRange>(count)
        var cursor = 0L
        for (i in 0 until count) {
            val length = baseSize + if (i < remainder) 1L else 0L
            val end = cursor + length - 1L
            ranges.add(ByteRange(index = i, start = cursor, end = end))
            cursor = end + 1L
        }
        return ranges
    }
}
