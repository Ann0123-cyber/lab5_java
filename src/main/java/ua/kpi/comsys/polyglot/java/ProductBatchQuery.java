package ua.kpi.comsys.polyglot.java;

import java.util.List;
import java.util.Objects;

/**
 * Immutable request for pricing a batch of products.
 *
 * @param productIds     identifiers of the products to price
 * @param categoryFilter category label of the batch
 */
public record ProductBatchQuery(List<Long> productIds, String categoryFilter) {

    /**
     * Validates the components and takes an immutable copy of the identifiers.
     */
    public ProductBatchQuery {
        Objects.requireNonNull(productIds, "Product IDs list required");
        Objects.requireNonNull(categoryFilter, "Category filter required");
        productIds = List.copyOf(productIds);
    }
}
