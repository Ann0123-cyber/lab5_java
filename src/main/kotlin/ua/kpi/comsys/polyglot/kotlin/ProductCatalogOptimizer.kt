package ua.kpi.comsys.polyglot.kotlin

import java.math.BigDecimal
import java.util.concurrent.Executors
import kotlinx.coroutines.ExecutorCoroutineDispatcher
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import ua.kpi.comsys.polyglot.java.JavaProductRepository
import ua.kpi.comsys.polyglot.java.PricingSummary
import ua.kpi.comsys.polyglot.java.ProductBatchQuery

/**
 * Prices product batches by querying the blocking [JavaProductRepository] concurrently on virtual threads.
 *
 * The optimizer owns its virtual-thread executor, so it must be closed when no longer needed.
 */
class ProductCatalogOptimizer(
    private val repository: JavaProductRepository
) : AutoCloseable {

    private val LoomDispatcher: ExecutorCoroutineDispatcher =
        Executors.newVirtualThreadPerTaskExecutor().asCoroutineDispatcher()

    /**
     * Looks up all products of the [query] in parallel and sums up their prices.
     *
     * Products unknown to the repository are valued at [defaultPrice].
     */
    suspend fun calculateBatchValue(query: ProductBatchQuery, defaultPrice: BigDecimal): PricingSummary =
        coroutineScope {
            val prices = query.productIds().map { id ->
                async(LoomDispatcher) { repository.findBasePrice(id) ?: defaultPrice }
            }.awaitAll()
            val sum = prices.fold(BigDecimal.ZERO, BigDecimal::add)
            PricingSummary(prices.size, sum, listOf(query.categoryFilter()))
        }

    /** Shuts down the virtual-thread executor. Repeated calls have no effect. */
    override fun close() {
        LoomDispatcher.close()
    }

    companion object {
        /** Creates an optimizer backed by the given [repository]. */
        @JvmStatic
        fun create(repository: JavaProductRepository): ProductCatalogOptimizer = ProductCatalogOptimizer(repository)
    }
}
