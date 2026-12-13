package com.example.model

import java.util.Locale
import java.util.UUID

object SrtParser {

    private val timeRegex = Regex(
        """(\d{1,2}):(\d{2}):(\d{2})[,.](\d{3})\s*-->\s*(\d{1,2}):(\d{2}):(\d{2})[,.](\d{3})"""
    )

    fun parse(srtContent: String): List<CaptionCue> {
        val normalized = srtContent.replace("\r\n", "\n").replace("\r", "\n").trim()
        if (normalized.isEmpty()) return emptyList()

        val blocks = normalized.split(Regex("""\n{2,}"""))
        val cues = mutableListOf<CaptionCue>()

        for (block in blocks) {
            val lines = block.lines().map { it.trimEnd() }.filter { it.isNotBlank() }
            if (lines.isEmpty()) continue
            val timeLineIndex = lines.indexOfFirst { timeRegex.containsMatchIn(it) }
            if (timeLineIndex < 0) continue

            val match = timeRegex.find(lines[timeLineIndex]) ?: continue
            val startMs = toMillis(
                match.groupValues[1].toLong(),
                match.groupValues[2].toLong(),
                match.groupValues[3].toLong(),
                match.groupValues[4].toLong()
            )
            val endMs = toMillis(
                match.groupValues[5].toLong(),
                match.groupValues[6].toLong(),
                match.groupValues[7].toLong(),
                match.groupValues[8].toLong()
            )
            val text = lines.drop(timeLineIndex + 1).joinToString(" ").trim()
            if (text.isNotEmpty() && endMs > startMs) {
                cues.add(CaptionCue(id = UUID.randomUUID().toString(), startMs = startMs, endMs = endMs, text = text))
            }
        }
        return cues.sortedBy { it.startMs }
    }

    fun format(cues: List<CaptionCue>): String {
        return cues.sortedBy { it.startMs }.mapIndexed { idx, cue ->
            "${idx + 1}\n${formatTimestamp(cue.startMs)} --> ${formatTimestamp(cue.endMs)}\n${cue.text}\n"
        }.joinToString("\n")
    }

    private fun toMillis(h: Long, m: Long, s: Long, ms: Long): Long {
        return ((h * 3600L) + (m * 60L) + s) * 1000L + ms
    }

    private fun formatTimestamp(ms: Long): String {
        val total = ms.coerceAtLeast(0L)
        val h = total / 3_600_000L
        val m = (total % 3_600_000L) / 60_000L
        val s = (total % 60_000L) / 1000L
        val rem = total % 1000L
        return String.format(Locale.US, "%02d:%02d:%02d,%03d", h, m, s, rem)
    }
}
