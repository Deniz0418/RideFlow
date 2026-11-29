package rideflow.finance;

import java.util.Objects;
import rideflow.model.VehicleCategory;

/**
 * MEMBER 4 — demand-based surge pricing.
 *
 * <p>Surge is expressed as a multiplier applied to the standard fare:</p>
 * <pre>
 * final fare = standard fare x demand multiplier
 * </pre>
 *
 * <p>The multiplier is driven by scarcity: the fewer eligible drivers Dispatch
 * can offer for a request, the more expensive the trip becomes. The table below
 * is deliberately small, documented and repeatable so that two runs of the same
 * scenario always quote identical fares:</p>
 *
 * <table border="1">
 *   <caption>Demand multiplier</caption>
 *   <tr><th>Eligible drivers</th><th>Multiplier</th><th>Meaning</th></tr>
 *   <tr><td>unknown (-1)</td><td>1.00</td><td>no scarcity signal, charge standard fare</td></tr>
 *   <tr><td>0</td><td>2.50</td><td>nobody available, maximum surge</td></tr>
 *   <tr><td>1</td><td>1.60</td><td>one driver for the request</td></tr>
 *   <tr><td>2</td><td>1.25</td><td>light competition for the request</td></tr>
 *   <tr><td>3 - 4</td><td>1.10</td><td>nearly balanced supply and demand</td></tr>
 *   <tr><td>5 or more</td><td>1.00</td><td>plenty of drivers, no surge</td></tr>
 * </table>
 *
 * <p>{@code maxMultiplier} caps the table so a configured ceiling can never be
 * exceeded.</p>
 */
public final class SurgePricing implements PricingStrategy {

    public static final double DEFAULT_MAX_MULTIPLIER = 2.50;
    /** Multiplier used when dispatch reports more than four eligible drivers. */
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

    /** Table lookup described in the class comment, capped by {@link #getMaxMultiplier()}. */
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
