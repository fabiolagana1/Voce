package com.example.tts

data class TextSegment(
    val index: Int,
    val text: String,
    val startsNewParagraph: Boolean = false,
)

object TextSegmenter {

    private const val SOFT_MAX_SENTENCE_CHARS = 135
    private val SENTENCE_BOUNDARY = Regex("(?<=[.!?…;:])\\s+")

    /**
     * Suddivide il testo completo frase per frase preservando i capoversi,
     * così l'intero testo rimane visibile in modo continuo e fluido con evidenziazione precisa.
     */
    fun segment(rawText: String): List<TextSegment> {
        val cleaned = rawText
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .trim()

        if (cleaned.isEmpty()) return emptyList()

        val result = mutableListOf<Pair<String, Boolean>>()
        val paragraphs = cleaned.split(Regex("\n+")).map { it.trim() }.filter { it.isNotEmpty() }

        for ((pIdx, paragraph) in paragraphs.withIndex()) {
            val sentences = paragraph
                .split(SENTENCE_BOUNDARY)
                .map { it.trim() }
                .filter { it.isNotEmpty() }

            var isFirstInParagraph = pIdx > 0
            for (sentence in sentences) {
                if (sentence.length <= SOFT_MAX_SENTENCE_CHARS) {
                    result.add(sentence to isFirstInParagraph)
                    isFirstInParagraph = false
                } else {
                    val chunks = splitLongSentence(sentence)
                    for (chunk in chunks) {
                        result.add(chunk to isFirstInParagraph)
                        isFirstInParagraph = false
                    }
                }
            }
        }

        return result.mapIndexed { idx, (content, newParagraph) ->
            TextSegment(
                index = idx,
                text = content,
                startsNewParagraph = newParagraph
            )
        }
    }

    private fun splitLongSentence(sentence: String): List<String> {
        // First try splitting softly at commas if the sentence is long
        val commaParts = sentence.split(Regex("(?<=,)\\s+"))
        val chunks = mutableListOf<String>()
        val buffer = StringBuilder()

        fun flushBuffer() {
            if (buffer.isNotEmpty()) {
                chunks.add(buffer.toString().trim())
                buffer.clear()
            }
        }

        for (part in commaParts) {
            if (part.length > SOFT_MAX_SENTENCE_CHARS) {
                flushBuffer()
                val words = part.split(Regex("\\s+"))
                for (word in words) {
                    if (buffer.isEmpty()) {
                        buffer.append(word)
                    } else if (buffer.length + 1 + word.length <= SOFT_MAX_SENTENCE_CHARS) {
                        buffer.append(' ').append(word)
                    } else {
                        flushBuffer()
                        buffer.append(word)
                    }
                }
                flushBuffer()
            } else if (buffer.isEmpty()) {
                buffer.append(part)
            } else if (buffer.length + 1 + part.length <= SOFT_MAX_SENTENCE_CHARS) {
                buffer.append(' ').append(part)
            } else {
                flushBuffer()
                buffer.append(part)
            }
        }
        flushBuffer()
        return chunks
    }
}
