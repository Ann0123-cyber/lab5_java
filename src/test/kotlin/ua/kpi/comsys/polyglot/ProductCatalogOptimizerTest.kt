package ua.kpi.comsys.polyglot

import java.math.BigDecimal
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.TimeUnit
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.measureTime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Timeout
import ua.kpi.comsys.polyglot.java.JavaProductRepository
import ua.kpi.comsys.polyglot.java.ProductBatchQuery
import ua.kpi.comsys.polyglot.kotlin.ProductCatalogOptimizer

@Timeout(value = 10, unit = TimeUnit.SECONDS)
class ProductCatalogOptimizerTest {

    private val repository = ThreadRecordingRepository()
    private val optimizer = ProductCatalogOptimizer(repository)

    @AfterTest
    fun closeOptimizer() {
        optimizer.close()
    }

    @Test
    fun `known products are summed by their base prices`() = runBlocking {
        val summary = optimizer.calculateBatchValue(query(1L, 2L, 3L), DEFAULT_PRICE)

        assertEquals(BigDecimal("264.74"), summary.totalCatalogValue())
        assertEquals(3, summary.processedCount())
    }

    @Test
    fun `unknown products are valued at the default price`() = runBlocking {
        val summary = optimizer.calculateBatchValue(query(UNKNOWN_ID, OTHER_UNKNOWN_ID), DEFAULT_PRICE)

        assertEquals(BigDecimal("11.00"), summary.totalCatalogValue())
        assertEquals(2, summary.processedCount())
    }

    @Test
    fun `known and unknown products can be mixed`() = runBlocking {
        val summary = optimizer.calculateBatchValue(query(1L, UNKNOWN_ID, 2L), DEFAULT_PRICE)

        assertEquals(BigDecimal("254.99"), summary.totalCatalogValue())
        assertEquals(3, summary.processedCount())
    }

    @Test
    fun `summary contains the category of the query`() = runBlocking {
        val summary = optimizer.calculateBatchValue(ProductBatchQuery(listOf(1L), "BOOKS"), DEFAULT_PRICE)

        assertEquals(listOf("BOOKS"), summary.categories())
    }

    @Test
    fun `empty batch has zero value`() {
        val summary = optimizer.calculateBatchValueAsync(emptyList()).join()

        assertEquals(0, summary.processedCount())
        assertEquals(0, summary.totalCatalogValue().compareTo(BigDecimal.ZERO))
    }

    @Test
    fun `products are looked up in parallel`() = runBlocking {
        val elapsed = measureTime {
            optimizer.calculateBatchValue(ProductBatchQuery((1L..10L).toList(), "ALL"), DEFAULT_PRICE)
        }

        assertTrue(elapsed < 1.seconds, "elapsed: $elapsed")
    }

    @Test
    fun `repository is called only from virtual threads`() = runBlocking {
        optimizer.calculateBatchValue(query(1L, 2L, UNKNOWN_ID), DEFAULT_PRICE)

        assertEquals(listOf(true, true, true), repository.virtualThreadFlags.toList())
    }

    @Test
    fun `optimizer can be closed twice`() {
        optimizer.close()
        optimizer.close()
    }

    @Test
    fun `async calculation is cancelled after close`() {
        optimizer.close()

        val future = optimizer.calculateBatchValueAsync(listOf(1L))

        assertFailsWith<CancellationException> { future.join() }
        assertTrue(repository.virtualThreadFlags.isEmpty())
    }

    @Test
    fun `running async calculation is cancelled by close`() {
        val future = optimizer.calculateBatchValueAsync(listOf(1L))

        optimizer.close()

        assertFailsWith<CancellationException> { future.join() }
    }

    @Test
    fun `suspending calculation is cancelled after close`() {
        optimizer.close()

        assertFailsWith<CancellationException> {
            runBlocking { optimizer.calculateBatchValue(query(1L), DEFAULT_PRICE) }
        }
    }

    private fun query(vararg ids: Long) = ProductBatchQuery(ids.toList(), "ALL")

    private class ThreadRecordingRepository : JavaProductRepository() {
        val virtualThreadFlags = ConcurrentLinkedQueue<Boolean>()

        override fun findBasePrice(productId: Long): BigDecimal? {
            virtualThreadFlags.add(Thread.currentThread().isVirtual)
            return super.findBasePrice(productId)
        }
    }

    private companion object {
        const val UNKNOWN_ID = 404L
        const val OTHER_UNKNOWN_ID = 405L
        val DEFAULT_PRICE = BigDecimal("5.50")
    }
}
