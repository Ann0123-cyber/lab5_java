package ua.kpi.comsys.polyglot.kotlin

import java.math.BigDecimal
import java.util.concurrent.CompletableFuture
import java.util.concurrent.Executors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExecutorCoroutineDispatcher
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.future.future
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

    private val scope = CoroutineScope(SupervisorJob() + LoomDispatcher)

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

    /**
     * Java-friendly facade over [calculateBatchValue] for the [DEFAULT_CATEGORY].
     *
     * Arguments are validated before the calculation starts, so invalid input fails in the calling thread.
     * After [close] the returned future completes with a cancellation exception.
     *
     * @throws IllegalArgumentException if [defaultPrice] is negative or [productIds] contains `null`
     */
    @JvmOverloads
    @Throws(IllegalArgumentException::class)
    fun calculateBatchValueAsync(
        productIds: List<Long>,
        defaultPrice: BigDecimal = BigDecimal.TEN
    ): CompletableFuture<PricingSummary> {
        require(defaultPrice.signum() >= 0) { "defaultPrice must not be negative" }
        // Java callers can pass null elements despite the non-null Kotlin type.
        val uncheckedIds: List<Long?> = productIds
        require(uncheckedIds.none { it == null }) { "productIds must not contain null" }

        val query = ProductBatchQuery(productIds, DEFAULT_CATEGORY)
        return scope.future { calculateBatchValue(query, defaultPrice) }
    }

    /**
     * Cancels calculations started by [calculateBatchValueAsync] and shuts down the virtual-thread executor.
     *
     * Repository lookups that are already blocked are not interrupted. Repeated calls have no effect.
     */
    override fun close() {
        scope.cancel()
        LoomDispatcher.close()
    }

    companion object {
        /** Category label used when the caller does not specify one. */
        const val DEFAULT_CATEGORY: String = "ALL"

        /** Creates an optimizer backed by the given [repository]. */
        @JvmStatic
        fun create(repository: JavaProductRepository): ProductCatalogOptimizer = ProductCatalogOptimizer(repository)
    }
}
