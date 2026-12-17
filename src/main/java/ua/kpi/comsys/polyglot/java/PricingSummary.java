package ua.kpi.comsys.polyglot.java;

import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;

/**
 * Immutable result of pricing a batch of products.
 *
 * @param processedCount    number of processed products
 * @param totalCatalogValue total value of the processed products
 * @param categories        categories covered by the batch
 */
public record PricingSummary(int processedCount, BigDecimal totalCatalogValue, List<String> categories) {

    /**
     * Validates the components and takes an immutable copy of the categories.
     */
    public PricingSummary {
        Objects.requireNonNull(totalCatalogValue, "Total catalog value required");
        categories = List.copyOf(Objects.requireNonNull(categories, "Categories required"));
        if (processedCount < 0) {
            throw new IllegalArgumentException("Processed count must not be negative");
        }
    }
}
