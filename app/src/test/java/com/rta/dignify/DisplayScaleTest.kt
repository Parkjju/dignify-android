package com.rta.dignify

import org.junit.Assert.assertEquals
import org.junit.Test

class DisplayScaleTest {
    @Test
    fun `caps font and widens narrow screens to 360dp`() {
        assertEquals(1f to 420, displayScale(1f, 420, 411))
        assertEquals(1.3f to 420, displayScale(2f, 420, 411))
        assertEquals(0.85f to 420, displayScale(0.85f, 420, 360))
        assertEquals(1f to 480, displayScale(1f, 540, 320))   // 1080px 폭: 320dp → 360dp
        assertEquals(1f to 336, displayScale(1f, 420, 200))   // 하한 0.8배
        assertEquals(1f to 420, displayScale(1f, 420, 0))     // 폭을 모르면 그대로
    }
}
