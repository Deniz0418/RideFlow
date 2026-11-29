package rideflow.finance;

import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;
import rideflow.model.VehicleCategory;

/**
 * MEMBER 4 — base fare plus a per-kilometre rate for the chosen vehicle type.
 *
 * <p>Rule agreed for this project:</p>
 * <pre>
 * standard fare = base fare + trip distance (km) x category rate
 * </pre>
 *
 * <p>Default rates follow the proposal table: Economy is the standard rate,
 * Premium charges a higher rate, XL charges the highest rate for its capacity.
 * The base fare covers the first part of every trip, so a zero-distance trip
 * still costs exactly the base fare.</p>
 *
 * <p>Scarcity is not considered here; {@link SurgePricing} decorates this
 * strategy to add a demand multiplier.</p>
 */
public final class StandardPricing implements PricingStrategy {

    public static final double DEFAULT_BASE_FARE = 2.50;

    private final double baseFare;
    private final Map<VehicleCategory, Double> ratePerKm;

    /** Economy 0.90/km, Premium 1.40/km, XL 1.70/km, base fare 2.50. */
    public StandardPricing() {
        this(DEFAULT_BASE_FARE, defaultRates());
    }

    public StandardPricing(double baseFare, Map<VehicleCategory, Double> ratePerKm) {
        if (!Double.isFinite(baseFare) || baseFare < 0)
            throw new IllegalArgumentException("Base fare must be finite and nonnegative");
        Objects.requireNonNull(ratePerKm, "Rates");
        Map<VehicleCategory, Double> copy = new EnumMap<>(VehicleCategory.class);
        for (VehicleCategory category : VehicleCategory.values()) {
            Double rate = ratePerKm.get(category);
            if (rate == null)
                throw new IllegalArgumentException("Missing rate for " + category);
            if (!Double.isFinite(rate) || rate < 0)
                throw new IllegalArgumentException("Rate for " + category + " must be finite and nonnegative");
            copy.put(category, rate);
        }
        this.baseFare = baseFare;
        this.ratePerKm = Map.copyOf(copy);
    }

    public static Map<VehicleCategory, Double> defaultRates() {
        Map<VehicleCategory, Double> rates = new EnumMap<>(VehicleCategory.class);
        rates.put(VehicleCategory.ECONOMY, 0.90);
        rates.put(VehicleCategory.PREMIUM, 1.40);
        rates.put(VehicleCategory.XL, 1.70);
        return rates;
    }

    public double getBaseFare() { return baseFare; }

    public double getRatePerKm(VehicleCategory category) {
        Objects.requireNonNull(category, "Category");
        return ratePerKm.get(category);
    }

    @Override
    public double quote(double distanceKm, VehicleCategory category, int eligibleCount) {
        Objects.requireNonNull(category, "Category");
        if (!Double.isFinite(distanceKm) || distanceKm < 0)
            throw new IllegalArgumentException("Distance must be finite and nonnegative");
        return PricingService.roundCurrency(baseFare + distanceKm * ratePerKm.get(category));
    }

    @Override
    public String name() { return "Standard"; }
}
