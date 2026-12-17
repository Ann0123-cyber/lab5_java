package ua.kpi.comsys.polyglot;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ua.kpi.comsys.polyglot.java.JavaProductRepository;
import ua.kpi.comsys.polyglot.java.PricingSummary;
import ua.kpi.comsys.polyglot.kotlin.ProductCatalogOptimizer;
import ua.kpi.comsys.polyglot.kotlin.ProductRepositoryExtensionsKt;

class CatalogOptimizerJavaApiTest {

    private static final long KNOWN_ID = 1L;
    private static final long UNKNOWN_ID = 404L;

    private final JavaProductRepository repository = new JavaProductRepository();
    private ProductCatalogOptimizer optimizer;

    @BeforeEach
    void createOptimizer() {
        optimizer = ProductCatalogOptimizer.create(repository);
    }

    @AfterEach
    void closeOptimizer() {
        optimizer.close();
    }

    @Test
    void extensionIsCallableAsStaticMethod() {
        assertEquals("<< STORE: KPI-COMSYS-MAIN >>", ProductRepositoryExtensionsKt.storeHeader(repository));
    }

    @Test
    void defaultCategoryIsAccessibleAsConstant() {
        assertEquals("ALL", ProductCatalogOptimizer.DEFAULT_CATEGORY);
    }

    @Test
    void shortOverloadUsesDefaultPriceOfTen() {
        PricingSummary summary = optimizer.calculateBatchValueAsync(List.of(KNOWN_ID, UNKNOWN_ID)).join();

        assertEquals(new PricingSummary(2, new BigDecimal("209.99"), List.of("ALL")), summary);
    }

    @Test
    void fullOverloadUsesExplicitDefaultPrice() {
        PricingSummary summary = optimizer
                .calculateBatchValueAsync(List.of(KNOWN_ID, UNKNOWN_ID), new BigDecimal("0.01"))
                .join();

        assertEquals(new PricingSummary(2, new BigDecimal("200.00"), List.of("ALL")), summary);
    }

    @Test
    void negativeDefaultPriceIsRejectedByTheCallItself() {
        List<Long> ids = List.of(KNOWN_ID);
        BigDecimal negativePrice = new BigDecimal("-0.01");

        var exception = assertThrows(IllegalArgumentException.class,
                () -> optimizer.calculateBatchValueAsync(ids, negativePrice));

        assertEquals("defaultPrice must not be negative", exception.getMessage());
    }

    @Test
    void nullProductIdIsRejectedByTheCallItself() {
        List<Long> ids = Arrays.asList(KNOWN_ID, null);

        var exception = assertThrows(IllegalArgumentException.class,
                () -> optimizer.calculateBatchValueAsync(ids));

        assertEquals("productIds must not contain null", exception.getMessage());
    }
}
