package org.teEcclesia.exams.engine

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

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
    fun `normalizeArabic strips diacritics tatweel and unifies alef teh marbuta alef maksura and digits`() {
        val input = "أَحْمَدُ إِبْرَاهِيم — قِبْطِيّة ١٢٣ ى"
        val result = normalizer.normalize(input, caseSensitive = false, normalizeArabic = true)
        assertThat(result).isEqualTo("احمد ابراهيم — قبطيه 123 ي")
    }

    @Test
    fun `extractBlankIndices returns sorted distinct indices`() {
        val indices = normalizer.extractBlankIndices("ولد في {{2}} ثم عاش في {{1}} و {{2}}")
        assertThat(indices).containsExactly(1, 2).inOrder()
    }
}
