package com.example.tts

data class TextSegment(
    val index: Int,
    val text: String
)

object TextSegmenter {

    private const val MAX_SEGMENT_CHARS = 240
    private val SENTENCE_BOUNDARY = Regex("(?<=[.!?…;])\\s+")

    fun segment(rawText: String): List<TextSegment> {
        val cleaned = rawText
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .trim()

        if (cleaned.isEmpty()) return emptyList()

        val result = mutableListOf<String>()
        val paragraphs = cleaned.split(Regex("\n+")).map { it.trim() }.filter { it.isNotEmpty() }

        for (paragraph in paragraphs) {
            if (paragraph.length <= MAX_SEGMENT_CHARS) {
                result.add(paragraph)
                continue
            }

            val sentences = paragraph.split(SENTENCE_BOUNDARY).map { it.trim() }.filter { it.isNotEmpty() }
            val currentBuffer = StringBuilder()

            for (sentence in sentences) {
                if (sentence.length > MAX_SEGMENT_CHARS) {
                    if (currentBuffer.isNotEmpty()) {
                        result.add(currentBuffer.toString().trim())
                        currentBuffer.clear()
                    }
                    result.addAll(splitLongSentence(sentence))
                } else if (currentBuffer.isEmpty()) {
                    currentBuffer.append(sentence)
                } else if (currentBuffer.length + 1 + sentence.length <= MAX_SEGMENT_CHARS) {
                    currentBuffer.append(' ').append(sentence)
                } else {
                    result.add(currentBuffer.toString().trim())
                    currentBuffer.clear()
                    currentBuffer.append(sentence)
                }
            }

            if (currentBuffer.isNotEmpty()) {
                result.add(currentBuffer.toString().trim())
            }
        }

        return result.mapIndexed { idx, content -> TextSegment(index = idx, text = content) }
    }

    private fun splitLongSentence(sentence: String): List<String> {
        val chunks = mutableListOf<String>()
        val words = sentence.split(Regex("\\s+"))
        val buffer = StringBuilder()
        for (word in words) {
            if (buffer.isEmpty()) {
                buffer.append(word)
            } else if (buffer.length + 1 + word.length <= MAX_SEGMENT_CHARS) {
                buffer.append(' ').append(word)
            } else {
                chunks.add(buffer.toString())
                buffer.clear()
                buffer.append(word)
            }
        }
        if (buffer.isNotEmpty()) {
            chunks.add(buffer.toString())
        }
        return chunks
    }
}
