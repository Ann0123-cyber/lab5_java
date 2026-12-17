package ua.kpi.comsys.java;

import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import ua.kpi.comsys.polyglot.java.JavaProductRepository;
import ua.kpi.comsys.polyglot.java.PricingSummary;
import ua.kpi.comsys.polyglot.kotlin.ProductCatalogOptimizer;
import ua.kpi.comsys.polyglot.kotlin.ProductRepositoryExtensionsKt;

/**
 * Java client that exercises the Kotlin catalog optimizer.
 */
public class HybridApp {

    private static final long UNKNOWN_PRODUCT_ID = 404L;

    /**
     * Runs the interop demonstration.
     *
     * @param args command-line arguments, not used
     */
    public static void main(String[] args) {
        System.out.println("=== Java 25 - Kotlin Polyglot Interop Application ===");
        var repo = new JavaProductRepository();
        String badge = ProductRepositoryExtensionsKt.storeHeader(repo);
        System.out.println("Extension Result: " + badge);

        try (var service = ProductCatalogOptimizer.create(repo)) {
            CompletableFuture<PricingSummary> future =
                    service.calculateBatchValueAsync(List.of(1L, 2L, 3L, 4L, 5L, UNKNOWN_PRODUCT_ID));
            var result = future.join();
            System.out.println("Processed result; " + result);

            var customResult = service
                    .calculateBatchValueAsync(List.of(1L, UNKNOWN_PRODUCT_ID), new BigDecimal("25.00"))
                    .join();
            System.out.println("Result with explicit default price: " + customResult);

            try {
                service.calculateBatchValueAsync(List.of(1L), BigDecimal.ONE.negate());
            } catch (IllegalArgumentException e) {
                System.out.println("Rejected request: " + e.getMessage());
            }
        }
    }
}
