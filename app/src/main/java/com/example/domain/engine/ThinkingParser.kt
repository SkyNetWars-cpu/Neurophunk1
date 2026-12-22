package com.example.domain.engine

/**
 * Pure-Kotlin parser that extracts reasoning blocks (<think>, <thought>, <reasoning>, <размышление>)
 * from streaming or completed model outputs so the UI can show a translucent live reasoning box
 * that automatically collapses into a single line once the final answer begins.
 */
object ThinkingParser {
    data class ParsedResponse(
        val thinking: String,
        val answer: String,
        val isThinkingInProgress: Boolean,
        val hasThinking: Boolean,
    )

    private val TAG_PAIRS = listOf(
        "<think>" to "</think>",
        "<thought>" to "</thought>",
        "<reasoning>" to "</reasoning>",
        "<размышление>" to "</размышление>",
    )

    fun split(raw: String, isStreaming: Boolean = false): ParsedResponse {
        if (raw.isEmpty()) {
            return ParsedResponse("", "", isThinkingInProgress = false, hasThinking = false)
        }

        val lower = raw.lowercase()
        val thoughts = mutableListOf<String>()
        val answer = StringBuilder()
        var pos = 0
        var inProgress = false
        var foundAny = false

        while (pos < raw.length) {
            var nextOpenIdx = -1
            var matchedPair: Pair<String, String>? = null
            for (pair in TAG_PAIRS) {
                val idx = lower.indexOf(pair.first, startIndex = pos)
                if (idx >= 0 && (nextOpenIdx < 0 || idx < nextOpenIdx)) {
                    nextOpenIdx = idx
                    matchedPair = pair
                }
            }

            if (nextOpenIdx < 0 || matchedPair == null) {
                // During streaming, hide a trailing partial opening tag like "<thi" until completed.
                val tail = raw.substring(pos)
                val hold = if (isStreaming) partialOpenTagTailLength(tail.lowercase()) else 0
                answer.append(if (hold > 0) tail.substring(0, tail.length - hold) else tail)
                break
            }

            foundAny = true
            answer.append(raw.substring(pos, nextOpenIdx))
            val contentStart = nextOpenIdx + matchedPair.first.length
            val closeIdx = lower.indexOf(matchedPair.second, startIndex = contentStart)

            if (closeIdx < 0) {
                val partialThought = raw.substring(contentStart)
                val hold = if (isStreaming) partialCloseTagTailLength(partialThought.lowercase(), matchedPair.second) else 0
                val visibleThought = if (hold > 0) partialThought.substring(0, partialThought.length - hold) else partialThought
                if (visibleThought.isNotBlank()) thoughts.add(visibleThought.trim())
                inProgress = isStreaming
                break
            } else {
                val block = raw.substring(contentStart, closeIdx).trim()
                if (block.isNotEmpty()) thoughts.add(block)
                pos = closeIdx + matchedPair.second.length
            }
        }

        return ParsedResponse(
            thinking = thoughts.joinToString("\n\n").trim(),
            answer = answer.toString().trimStart('\r', '\n').trim(),
            isThinkingInProgress = inProgress,
            hasThinking = foundAny,
        )
    }

    /** Returns only the final answer text for conversation history and TTS playback. */
    fun stripThinking(raw: String): String {
        val parsed = split(raw, isStreaming = false)
        return if (parsed.hasThinking) parsed.answer else raw
    }

    private fun partialOpenTagTailLength(lowerText: String): Int {
        val maxLen = TAG_PAIRS.maxOf { it.first.length } - 1
        val window = minOf(lowerText.length, maxLen)
        for (len in window downTo 1) {
            val suffix = lowerText.substring(lowerText.length - len)
            if (TAG_PAIRS.any { it.first.startsWith(suffix) }) return len
        }
        return 0
    }

    private fun partialCloseTagTailLength(lowerText: String, closeTag: String): Int {
        val window = minOf(lowerText.length, closeTag.length - 1)
        for (len in window downTo 1) {
            val suffix = lowerText.substring(lowerText.length - len)
            if (closeTag.startsWith(suffix)) return len
        }
        return 0
    }
}
