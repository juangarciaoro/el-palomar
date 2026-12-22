package com.juangarciaoro.elpalomar.ui.theme

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalTime

/** El modo noche va de las 22:00 (incluidas) a las 9:00 (sin incluir). */
class ModoNocheTest {
    @Test
    fun franjaDe22A9() {
        assertFalse(esHoraDeNoche(LocalTime.of(21, 59)))
        assertTrue(esHoraDeNoche(LocalTime.of(22, 0)))
        assertTrue(esHoraDeNoche(LocalTime.of(0, 0)))
        assertTrue(esHoraDeNoche(LocalTime.of(3, 12)))
        assertTrue(esHoraDeNoche(LocalTime.of(8, 59)))
        assertFalse(esHoraDeNoche(LocalTime.of(9, 0)))
        assertFalse(esHoraDeNoche(LocalTime.of(14, 0)))
    }
}
