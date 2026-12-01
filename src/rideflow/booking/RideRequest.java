package rideflow.booking;

import java.util.Objects;
import rideflow.model.Location;
import rideflow.model.Passenger;
import rideflow.model.VehicleCategory;

/**
 * MEMBER 2 — immutable booking request submitted by a passenger.
 *
 * <p>Validates non-null references, party size bounds (1–6), and vehicle
 * capacity compatibility (5–6 passengers require {@link VehicleCategory#XL})
 * at construction time.</p>
 */
public final class RideRequest {
    private final Passenger passenger;
    private final Location pickup;
    private final Location destination;
    private final int partySize;
    private final VehicleCategory category;
    private final int requestedMinute;

    public RideRequest(Passenger passenger, Location pickup, Location destination,
                       int partySize, VehicleCategory category) {
        this(passenger, pickup, destination, partySize, category, 0);
    }

    public RideRequest(Passenger passenger, Location pickup, Location destination,
                       int partySize, VehicleCategory category, int requestedMinute) {
        this.passenger = Objects.requireNonNull(passenger, "Passenger must not be null");
        this.pickup = Objects.requireNonNull(pickup, "Pickup location must not be null");
        this.destination = Objects.requireNonNull(destination, "Destination location must not be null");
        this.category = Objects.requireNonNull(category, "Vehicle category must not be null");

        if (partySize < 1 || partySize > 6) {
            throw new IllegalArgumentException("Party size must be between 1 and 6: " + partySize);
        }
        if (partySize > 4 && category != VehicleCategory.XL) {
            throw new IllegalArgumentException(
                    "Party size of 5 or 6 requires XL vehicle category, got: " + category);
        }
        if (requestedMinute < 0) {
            throw new IllegalArgumentException("Requested minute cannot be negative: " + requestedMinute);
        }

        this.partySize = partySize;
        this.requestedMinute = requestedMinute;
    }

    public Passenger getPassenger() {
        return passenger;
    }

    public Location getPickup() {
        return pickup;
    }

    public Location getDestination() {
        return destination;
    }

    public int getPartySize() {
        return partySize;
    }

    public VehicleCategory getCategory() {
        return category;
    }

    public int getRequestedMinute() {
        return requestedMinute;
    }

    /** Returns straight-line trip distance in kilometres from pickup to destination. */
    public double getTripDistanceKm() {
        return pickup.distanceTo(destination);
    }
}
