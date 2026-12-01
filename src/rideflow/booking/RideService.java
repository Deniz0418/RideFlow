package rideflow.booking;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import rideflow.fleet.UserDirectory;
import rideflow.model.Driver;
import rideflow.model.Location;
import rideflow.model.Passenger;
import rideflow.model.VehicleCategory;

/**
 * MEMBER 2 — central booking repository and lifecycle coordinator.
 *
 * <p>Owns ride storage, sequential ID generation, passenger active-ride
 * conflict enforcement, and guarded state transitions. External side effects
 * (driver release, waiting queue retry, payment processing) are orchestrated
 * by {@code SimulationEngine} to avoid duplicate processing.</p>
 */
public final class RideService {
    private final UserDirectory users;
    private final Map<String, Ride> rides = new LinkedHashMap<>();
    private int nextRideSequence = 1;

    public RideService(UserDirectory users) {
        this.users = Objects.requireNonNull(users, "UserDirectory must not be null");
    }

    /** No-arg constructor retained for standalone unit tests without a shared directory. */
    public RideService() {
        this.users = null;
    }

    /**
     * Validates the passenger, party/category rules, and active-ride conflict
     * constraint, then creates and stores a new {@link RideStatus#REQUESTED} ride.
     */
    public Ride requestRide(Passenger passenger, Location pickup, Location destination,
                            int partySize, VehicleCategory category, int minute) {
        Objects.requireNonNull(passenger, "Passenger must not be null");
        if (minute < 0) {
            throw new IllegalArgumentException("Requested minute cannot be negative: " + minute);
        }

        if (users != null) {
            Passenger registered = users.getPassenger(passenger.getId());
            if (registered != passenger) {
                throw new IllegalArgumentException(
                        "Passenger instance is not the registered account for ID: " + passenger.getId());
            }
        }

        boolean hasActive = rides.values().stream()
                .anyMatch(r -> r.getRequest().getPassenger().getId().equals(passenger.getId())
                        && r.getStatus().isActive());
        if (hasActive) {
            throw new IllegalStateException(
                    "Passenger " + passenger.getId() + " already has an active ride");
        }

        RideRequest request = new RideRequest(passenger, pickup, destination, partySize, category, minute);
        String rideId = String.format("R%03d", nextRideSequence++);
        Ride ride = new Ride(rideId, request, minute);
        rides.put(rideId, ride);
        return ride;
    }

    /** Returns the ride for {@code id}, or throws {@link IllegalArgumentException} if unknown. */
    public Ride getRide(String id) {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("Ride ID must not be blank");
        }
        Ride ride = rides.get(id.strip());
        if (ride == null) {
            throw new IllegalArgumentException("Unknown ride ID: " + id);
        }
        return ride;
    }

    /** Returns an unmodifiable snapshot of all rides in creation order. */
    public List<Ride> listRides() {
        return List.copyOf(rides.values());
    }

    public void queueRide(String id, int minute) {
        getRide(id).queue(minute);
    }

    public void assignDriver(String id, Driver driver, double fare, int minute) {
        getRide(id).assign(driver, fare, minute);
    }

    public void markEnRoute(String id, int minute) {
        getRide(id).markEnRoute(minute);
    }

    public void startRide(String id, int minute) {
        getRide(id).startTrip(minute);
    }

    public void completeRide(String id, int minute) {
        getRide(id).complete(minute);
    }

    public void cancelRide(String id, int minute) {
        getRide(id).cancel(minute);
    }
}
