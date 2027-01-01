package com.avisera

import com.avisera.finance.parseAmount
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals

class AmountTests {
    @Test
    fun `reads written rupiah amounts and rejects ambiguous ones`() {
        val expected = mapOf(
            "35k" to 35_000L, "35rb" to 35_000L, "Rp35.000" to 35_000L, "Rp 1.250.000" to 1_250_000L,
            "1,5jt" to 1_500_000L, "8 juta" to 8_000_000L, "20000" to 20_000L,
            "1.250,50" to null, "1.5" to null, "0" to null, "abc" to null, "" to null,
        )
        expected.forEach { (text, value) -> assertEquals(value, parseAmount(text), text) }
    }
}
