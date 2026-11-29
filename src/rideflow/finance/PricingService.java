package rideflow.finance;

import java.util.Objects;
import rideflow.booking.RideRequest;
import rideflow.model.VehicleCategory;

/**
 * MEMBER 4 — the single entry point used by the rest of the application for
 * fare quotations (Dispatch when it assigns a driver, the console for display).
 *
 * <p>The service owns one {@link PricingStrategy} and can swap it at runtime,
 * which is the Strategy pattern the UML requires: Dispatch never needs to know
 * whether a quote came from {@link StandardPricing} or {@link SurgePricing}.</p>
 *
 * <p>Money is handled as {@code double} but every quote is rounded to whole
 * cents with {@link #roundCurrency(double)} so repeated arithmetic never drifts
 * by fractions of a cent.</p>
 */
public final class PricingService {

    private PricingStrategy strategy;

    /** Standard (non-surge) pricing. */
    public PricingService() {
        this(new StandardPricing());
    }

    public PricingService(PricingStrategy strategy) {
        this.strategy = Objects.requireNonNull(strategy, "Pricing strategy");
    }

    public PricingStrategy getStrategy() { return strategy; }

    public void setStrategy(PricingStrategy strategy) {
        this.strategy = Objects.requireNonNull(strategy, "Pricing strategy");
    }

    /**
     * Quotes a request when Dispatch did not supply a scarcity signal, so surge
     * pricing falls back to the standard fare. Prefer
     * {@link #quote(RideRequest, int)} when the eligible-driver count is known.
     */
    public double quote(RideRequest request) {
        return quote(request, PricingStrategy.UNKNOWN_ELIGIBLE);
    }

    /** Quotes a request using the number of eligible drivers Dispatch found. */
    public double quote(RideRequest request, int eligibleCount) {
        return strategy.quote(request, eligibleCount);
    }

    /** Numeric form used by tests and by the console when no request exists yet. */
    public double quote(double distanceKm, VehicleCategory category, int eligibleCount) {
        return strategy.quote(distanceKm, category, eligibleCount);
    }

    /**
     * Rounds to cents, half-up, without introducing binary floating point noise
     * such as {@code 11.500000000000002}.
     */
    public static double roundCurrency(double amount) {
        if (!Double.isFinite(amount))
            throw new IllegalArgumentException("Amount must be finite");
        return Math.round(amount * 100.0) / 100.0;
    }
}
