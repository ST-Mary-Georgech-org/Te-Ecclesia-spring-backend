package org.teEcclesia.exams.engine

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import java.util.Locale

class TextNormalizerTest {

    private val normalizer = TextNormalizer()

    @Test
    fun `normalize collapses whitespace and lowercases latin text`() {
        val result = normalizer.normalize("  Saint   George  ", caseSensitive = false, normalizeArabic = false)
        assertThat(result).isEqualTo("saint george")
    }

    @Test
    fun `normalize preserves case when caseSensitive is true`() {
        val result = normalizer.normalize("  Saint   George  ", caseSensitive = true, normalizeArabic = false)
        assertThat(result).isEqualTo("Saint George")
    }

    @Test
    fun `normalize uses Locale ROOT for case folding`() {
        val previous = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"))
            val result = normalizer.normalize("TITLE", caseSensitive = false, normalizeArabic = false)
            assertThat(result).isEqualTo("title")
        } finally {
            Locale.setDefault(previous)
        }
    }

    @Test
    fun `normalizeArabic strips diacritics tatweel and unifies alef teh marbuta alef maksura hamza and digits`() {
        val input = "أَحْمَدُ إِبْرَاهِيم — قِبْطِيّة ١٢٣ ى رئيس مؤمن"
        val result = normalizer.normalize(input, caseSensitive = false, normalizeArabic = true)
        assertThat(result).isEqualTo("احمد ابراهيم — قبطيه 123 ي رءيس مءمن")
    }

    @Test
    fun `normalizeArabic re-trims and collapses whitespace after stripping diacritics and tatweel`() {
        val input = "  أحمد   ـًـ   علي  "
        val result = normalizer.normalize(input, caseSensitive = false, normalizeArabic = true)
        assertThat(result).isEqualTo("احمد علي")

        val onlyDiacritics = normalizer.normalize("  ـًـُ  ", caseSensitive = false, normalizeArabic = true)
        assertThat(onlyDiacritics).isEmpty()
    }

    @Test
    fun `extractBlankIndices returns sorted distinct indices`() {
        val indices = normalizer.extractBlankIndices("ولد في {{2}} ثم عاش في {{1}} و {{2}}")
        assertThat(indices).containsExactly(1, 2).inOrder()
    }

    @Test
    fun `normalize folds Coptic uppercase to lowercase when caseSensitive is false`() {
        val result = normalizer.normalize(
            raw = "Ⲁⲅⲁⲡⲏ Ϣⲏⲣⲓ",
            caseSensitive = false,
            normalizeArabic = false,
            normalizeCopticDiacritics = false
        )
        assertThat(result).isEqualTo("ⲁⲅⲁⲡⲏ ϣⲏⲣⲓ")
    }

    @Test
    fun `normalizeCopticDiacritics strips jinikim and overline when enabled`() {
        val input = "ⲡ\u0300ⲭⲱ ⲙ\u0304ⲙⲟⲛ"
        val stripped = normalizer.normalize(
            raw = input,
            caseSensitive = false,
            normalizeArabic = false,
            normalizeCopticDiacritics = true
        )
        assertThat(stripped).isEqualTo("ⲡⲭⲱ ⲙⲙⲟⲛ")

        val preserved = normalizer.normalize(
            raw = input,
            caseSensitive = false,
            normalizeArabic = false,
            normalizeCopticDiacritics = false
        )
        assertThat(preserved).isEqualTo("ⲡ\u0300ⲭⲱ ⲙ\u0304ⲙⲟⲛ")
    }
}
