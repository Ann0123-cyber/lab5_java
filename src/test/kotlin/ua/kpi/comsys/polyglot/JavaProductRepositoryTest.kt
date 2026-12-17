package ua.kpi.comsys.polyglot

import java.math.BigDecimal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.measureTime
import ua.kpi.comsys.polyglot.java.JavaProductRepository

class JavaProductRepositoryTest {

    private val repository = JavaProductRepository()

    @Test
    fun `known product has a fixed price`() {
        assertEquals(BigDecimal("199.99"), repository.findBasePrice(1L))
    }

    @Test
    fun `catalog contains ten products`() {
        (1L..10L).forEach { id -> assertNotNull(repository.findBasePrice(id), "price of product $id") }
    }

    @Test
    fun `unknown product has no price`() {
        assertNull(repository.findBasePrice(UNKNOWN_ID))
    }

    @Test
    fun `lookup blocks for the simulated latency`() {
        val elapsed = measureTime { repository.findBasePrice(1L) }

        assertTrue(elapsed in MIN_DELAY..(MAX_DELAY + SCHEDULING_TOLERANCE), "elapsed: $elapsed")
    }

    @Test
    fun `interrupted lookup fails and keeps the interrupt flag`() {
        Thread.currentThread().interrupt()

        val exception = assertFailsWith<IllegalStateException> { repository.findBasePrice(1L) }

        assertTrue(Thread.interrupted(), "interrupt flag must be restored")
        assertEquals("Price lookup interrupted", exception.message)
        assertIs<InterruptedException>(exception.cause)
    }

    private companion object {
        const val UNKNOWN_ID = 404L
        val MIN_DELAY = 150.milliseconds
        val MAX_DELAY = 250.milliseconds
        val SCHEDULING_TOLERANCE = 100.milliseconds
    }
}
