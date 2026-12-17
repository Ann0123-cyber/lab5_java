package ua.kpi.comsys.polyglot;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import ua.kpi.comsys.polyglot.java.PricingSummary;
import ua.kpi.comsys.polyglot.java.ProductBatchQuery;

class ProductRecordsTest {

    @Test
    void queryRequiresProductIds() {
        var exception = assertThrows(NullPointerException.class, () -> new ProductBatchQuery(null, "ALL"));

        assertEquals("Product IDs list required", exception.getMessage());
    }

    @Test
    void queryRequiresCategoryFilter() {
        var exception = assertThrows(NullPointerException.class, () -> new ProductBatchQuery(List.of(1L), null));

        assertEquals("Category filter required", exception.getMessage());
    }

    @Test
    void queryRejectsNullProductId() {
        List<Long> ids = Arrays.asList(1L, null);

        assertThrows(NullPointerException.class, () -> new ProductBatchQuery(ids, "ALL"));
    }

    @Test
    void queryProductIdsAreUnmodifiable() {
        var query = new ProductBatchQuery(new ArrayList<>(List.of(1L)), "ALL");

        assertThrows(UnsupportedOperationException.class, () -> query.productIds().add(2L));
    }

    @Test
    void queryIsIndependentOfSourceList() {
        List<Long> source = new ArrayList<>(List.of(1L));
        var query = new ProductBatchQuery(source, "ALL");

        source.add(2L);

        assertEquals(List.of(1L), query.productIds());
    }

    @Test
    void summaryRequiresTotalCatalogValue() {
        var exception = assertThrows(NullPointerException.class,
                () -> new PricingSummary(1, null, List.of("ALL")));

        assertEquals("Total catalog value required", exception.getMessage());
    }

    @Test
    void summaryRequiresCategories() {
        var exception = assertThrows(NullPointerException.class,
                () -> new PricingSummary(1, BigDecimal.ONE, null));

        assertEquals("Categories required", exception.getMessage());
    }

    @Test
    void summaryRejectsNegativeProcessedCount() {
        var exception = assertThrows(IllegalArgumentException.class,
                () -> new PricingSummary(-1, BigDecimal.ONE, List.of("ALL")));

        assertEquals("Processed count must not be negative", exception.getMessage());
    }
}
