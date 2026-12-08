package org.teEcclesia.exams.engine

import org.springframework.stereotype.Component
import java.text.Normalizer
import java.util.Locale

@Component
class TextNormalizer {

    fun normalize(
        raw: String,
        caseSensitive: Boolean,
        normalizeArabic: Boolean,
        normalizeCopticDiacritics: Boolean = false
    ): String {
        var text = Normalizer.normalize(raw, Normalizer.Form.NFC)
            .trim()
            .replace(WHITESPACE_REGEX, " ")
        if (!caseSensitive) {
            text = text.lowercase(Locale.ROOT)
        }
        if (normalizeCopticDiacritics) {
            val builder = StringBuilder(text.length)
            for (ch in text) {
                if (ch in '\u0300'..'\u036F' || ch in '\uFE24'..'\uFE26') {
                    continue
                }
                builder.append(ch)
            }
            text = builder.toString().trim().replace(WHITESPACE_REGEX, " ")
        }
        if (normalizeArabic) {
            val builder = StringBuilder(text.length)
            for (ch in text) {
                if (ch in '\u064B'..'\u065F' || ch == '\u0670' || ch == '\u0640') {
                    continue
                }
                val mapped = when (ch) {
                    '\u0623', '\u0625', '\u0622', '\u0671' -> '\u0627'
                    '\u0629' -> '\u0647'
                    '\u0649' -> '\u064A'
                    '\u0626', '\u0624' -> '\u0621'
                    in '\u0660'..'\u0669' -> ('0'.code + (ch.code - '\u0660'.code)).toChar()
                    in '\u06F0'..'\u06F9' -> ('0'.code + (ch.code - '\u06F0'.code)).toChar()
                    else -> ch
                }
                builder.append(mapped)
            }
            text = builder.toString().trim().replace(WHITESPACE_REGEX, " ")
        }
        return text
    }

    fun extractBlankIndices(questionText: String): List<Int> {
        return BLANK_PLACEHOLDER_REGEX.findAll(questionText)
            .mapNotNull { it.groupValues[1].toIntOrNull() }
            .distinct()
            .sorted()
            .toList()
    }

    private companion object {
        val WHITESPACE_REGEX = Regex("\\s+")
        val BLANK_PLACEHOLDER_REGEX = Regex("""\{\{(\d+)\}\}""")
    }
}
