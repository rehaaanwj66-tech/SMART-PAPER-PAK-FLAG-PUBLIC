package com.example

import com.example.model.DimensionUnit
import com.example.model.ExamLanguage
import com.example.model.PageLayoutConfig
import com.example.model.PageOrientation
import com.example.model.PageSizePreset
import com.example.model.QuestionRulesConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PaperStudioLogicTest {

    @Test
    fun layoutEffectiveDimensionsRespectOrientationAndInches() {
        val portraitA4 = PageLayoutConfig(
            preset = PageSizePreset.A4,
            orientation = PageOrientation.PORTRAIT
        )
        assertEquals(210f, portraitA4.effectiveWidthMm(), 0.01f)
        assertEquals(297f, portraitA4.effectiveHeightMm(), 0.01f)

        val landscapeCustomInches = PageLayoutConfig(
            preset = PageSizePreset.CUSTOM,
            customWidth = 8.5f,
            customHeight = 11f,
            customUnit = DimensionUnit.IN,
            orientation = PageOrientation.LANDSCAPE
        )
        assertEquals(279.4f, landscapeCustomInches.effectiveWidthMm(), 0.2f)
        assertEquals(215.9f, landscapeCustomInches.effectiveHeightMm(), 0.2f)
    }

    @Test
    fun questionRulesCalculatedMarksHonorsAttemptRules() {
        val rules = QuestionRulesConfig(
            mcqCount = 10,
            mcqMarksEach = 1,
            shortCount = 8,
            shortAttemptCount = 5,
            shortMarksEach = 2,
            longCount = 4,
            longAttemptCount = 3,
            longMarksEach = 10
        )
        assertEquals(50, rules.calculatedMarks())
    }

    @Test
    fun languageRtlFlagMatchesUrdu() {
        assertTrue(ExamLanguage.URDU.isRtl)
        assertFalse(ExamLanguage.ENGLISH.isRtl)
        assertFalse(ExamLanguage.BILINGUAL.isRtl)
    }
}
