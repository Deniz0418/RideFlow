package rideflow.finance;

import java.util.Objects;
import rideflow.booking.RideRequest;
import rideflow.model.VehicleCategory;

/**
 * MEMBER 4 — strategy interface for fare calculation.
 *
 * <p>A strategy converts a trip distance and a vehicle category into a quoted
 * fare. {@code eligibleCount} is the number of drivers Dispatch could see for
 * the request: a scarcity signal used by {@link SurgePricing} and ignored by
 * {@link StandardPricing}. Pass {@link #UNKNOWN_ELIGIBLE} when no dispatch
 * information is available; strategies must then behave as "no surge".</p>
 *
 * <p>Implementations are pure: the same inputs always produce the same fare.
 * That keeps quotes repeatable and lets Dispatch fix a fare when it assigns a
 * driver (a confirmed fare must not change afterwards).</p>
 */
public interface PricingStrategy {

    /** Eligible-count value meaning "dispatch did not supply a scarcity signal". */
    int UNKNOWN_ELIGIBLE = -1;

    /**
     * Quotes a fare.
     *
     * @param distanceKm    trip distance in kilometres, finite and nonnegative
     * @param category      requested vehicle category
     * @param eligibleCount number of currently eligible drivers, or {@link #UNKNOWN_ELIGIBLE}
     * @return fare in currency units, rounded to cents
     */
    double quote(double distanceKm, VehicleCategory category, int eligibleCount);

    /**
     * Quotes a fare for a booking request. The default implementation reads the
     * distance and category from the request so concrete strategies only have to
     * implement the numeric form above.
     */
    default double quote(RideRequest request, int eligibleCount) {
        Objects.requireNonNull(request, "Request");
        return quote(request.getTripDistanceKm(), request.getCategory(), eligibleCount);
    }

    /** Human-readable strategy name used by quotes and analytics reports. */
    default String name() {
        return getClass().getSimpleName();
    }
}
