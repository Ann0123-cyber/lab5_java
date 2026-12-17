package ua.kpi.comsys.polyglot.java;

import java.math.BigDecimal;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import org.jspecify.annotations.Nullable;

/**
 * In-memory product repository that simulates blocking I/O latency.
 */
public class JavaProductRepository {

    private static final long MIN_DELAY_MILLIS = 150;
    private static final long MAX_DELAY_MILLIS = 250;

    private final Map<Long, BigDecimal> basePrices = Map.of(
            1L, new BigDecimal("199.99"),
            2L, new BigDecimal("49.50"),
            3L, new BigDecimal("15.25"),
            4L, new BigDecimal("320.00"),
            5L, new BigDecimal("75.80"),
            6L, new BigDecimal("8.99"),
            7L, new BigDecimal("1249.00"),
            8L, new BigDecimal("560.40"),
            9L, new BigDecimal("27.35"),
            10L, new BigDecimal("99.90"));

    /**
     * Finds the base price of a product, blocking the calling thread for the simulated latency.
     *
     * @param productId product identifier
     * @return the base price, or {@code null} if the product is unknown
     * @throws IllegalStateException if the thread is interrupted while waiting
     */
    public @Nullable BigDecimal findBasePrice(long productId) {
        simulateLatency();
        return basePrices.get(productId);
    }

    /**
     * Returns the location code of the store.
     *
     * @return the store location
     */
    public String getStoreLocation() {
        return "KPI-COMSYS-MAIN";
    }

    private static void simulateLatency() {
        try {
            Thread.sleep(ThreadLocalRandom.current().nextLong(MIN_DELAY_MILLIS, MAX_DELAY_MILLIS + 1));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Price lookup interrupted", e);
        }
    }
}
