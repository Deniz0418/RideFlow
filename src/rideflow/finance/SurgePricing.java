package rideflow.finance;

import java.util.Objects;
import rideflow.model.VehicleCategory;

/**
 * Demand-based surge pricing.
 *
 * The final fare is the standard fare multiplied by a demand multiplier. The
 * multiplier depends on the number of eligible drivers:
 * - Unknown count (-1): 1.00, use the standard fare.
 * - 0 drivers: 2.50, maximum surge.
 * - 1 driver: 1.60.
 * - 2 drivers: 1.25.
 * - 3–4 drivers: 1.10.
 * - 5 or more drivers: 1.00, no surge.
 *
 * The configured maximum multiplier caps the result. The rules are deterministic,
 * so the same request and driver availability always produce the same fare.
 */
public final class SurgePricing implements PricingStrategy {

    public static final double DEFAULT_MAX_MULTIPLIER = 2.50;
    /**
     * Multiplier used when dispatch reports more than four eligible drivers.
     */
    public static final double BALANCED_MULTIPLIER = 1.10;
    public static final int BALANCED_THRESHOLD = 5;

    private final PricingStrategy base;
    private final double maxMultiplier;

    public SurgePricing() {
        this(new StandardPricing(), DEFAULT_MAX_MULTIPLIER);
    }

    public SurgePricing(PricingStrategy base, double maxMultiplier) {
        this.base = Objects.requireNonNull(base, "Base pricing strategy");
        if (!Double.isFinite(maxMultiplier) || maxMultiplier < 1.0)
            throw new IllegalArgumentException("Maximum multiplier must be finite and at least 1.0");
        this.maxMultiplier = maxMultiplier;
    }

    public PricingStrategy getBase() { return base; }

    public double getMaxMultiplier() { return maxMultiplier; }

    /**
     * Table lookup described in the class comment, capped by getMaxMultiplier().
     */
    public double multiplierFor(int eligibleCount) {
        double multiplier;
        if (eligibleCount == UNKNOWN_ELIGIBLE) {
            multiplier = 1.0;
        } else if (eligibleCount < UNKNOWN_ELIGIBLE) {
            throw new IllegalArgumentException("Eligible count cannot be below " + UNKNOWN_ELIGIBLE);
        } else if (eligibleCount == 0) {
            multiplier = maxMultiplier;
        } else if (eligibleCount == 1) {
            multiplier = 1.60;
        } else if (eligibleCount == 2) {
            multiplier = 1.25;
        } else if (eligibleCount < BALANCED_THRESHOLD) {
            multiplier = BALANCED_MULTIPLIER;
        } else {
            multiplier = 1.0;
        }
        return Math.min(multiplier, maxMultiplier);
    }

    @Override
    public double quote(double distanceKm, VehicleCategory category, int eligibleCount) {
        double standard = base.quote(distanceKm, category, eligibleCount);
        return PricingService.roundCurrency(standard * multiplierFor(eligibleCount));
    }

    @Override
    public String name() { return "Surge(" + base.name() + ")"; }
}
