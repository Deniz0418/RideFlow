package rideflow.dispatch;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import rideflow.booking.Ride;
import rideflow.booking.RideRequest;
import rideflow.booking.RideService;
import rideflow.booking.RideStatus;
import rideflow.finance.PricingService;
import rideflow.fleet.FleetManager;
import rideflow.model.Driver;

/**
 * Coordinates driver matching, reservations, fare quotation and the waiting queue.
 */
public final class DispatchService {

    private final FleetManager fleet;
    private final RideService rides;
    private final WaitingQueue waitingQueue = new WaitingQueue();

    private MatchingStrategy strategy;
    private PricingService pricing;
    private int totalDispatchedCount;
    private long totalWaitMinutes;

    public DispatchService(FleetManager fleet, RideService rides) {
        this(fleet, rides, new NearestDriverStrategy(), null);
    }

    public DispatchService(FleetManager fleet, RideService rides,
            MatchingStrategy strategy, PricingService pricing) {
        this.fleet = Objects.requireNonNull(fleet, "Fleet must not be null");
        this.rides = Objects.requireNonNull(rides, "Ride service must not be null");
        this.strategy = strategy == null ? new NearestDriverStrategy() : strategy;
        this.pricing = pricing;
    }

    public void setStrategy(MatchingStrategy strategy) {
        this.strategy = Objects.requireNonNull(strategy, "Matching strategy must not be null");
    }

    public MatchingStrategy getStrategy() { return strategy; }

    public void setPricingService(PricingService pricing) { this.pricing = pricing; }

    /**
     * Attempts to assign one eligible driver, otherwise places the ride in FIFO waiting order.
     */
    public void dispatchRide(String id, int minute) {
        if (id == null || id.isBlank())
            throw new IllegalArgumentException("Ride ID must not be blank");

        Ride ride = rides.getRide(id);
        RideStatus status = ride.getStatus();
        if (status != RideStatus.REQUESTED && status != RideStatus.QUEUED) {
            waitingQueue.remove(id);
            return;
        }

        RideRequest request = ride.getRequest();
        List<Driver> eligible = fleet.getEligibleDrivers(request);
        Optional<Driver> chosen = strategy.chooseDriver(request, eligible);

        if (chosen.isPresent()) {
            Driver driver = chosen.get();
            boolean reserved = fleet.reserveDriver(driver.getId(), id, minute);
            if (reserved) {
                try {
                    double fare = pricing != null
                            ? pricing.quote(request, eligible.size())
                            : calculateFallbackFare(request);
                    rides.assignDriver(id, driver, fare, minute);
                    waitingQueue.remove(id);
                    totalDispatchedCount++;
                    totalWaitMinutes += Math.max(0, minute - request.getRequestedMinute());
                    return;
                } catch (RuntimeException exception) {
                    // A failed booking assignment must not leave the driver reserved.
                    fleet.releaseDriver(driver.getId(), id, minute);
                    throw exception;
                }
            }
        }

        if (ride.getStatus() == RideStatus.REQUESTED) {
            rides.queueRide(id, minute);
        }
        waitingQueue.add(id);
    }

    /**
     * Retries queued rides in FIFO order whenever the simulation has a dispatch opportunity.
     */
    public void retryWaitingQueue(int minute) {
        for (String id : waitingQueue.snapshot()) {
            Ride ride = rides.getRide(id);
            if (ride.getStatus() != RideStatus.QUEUED) {
                waitingQueue.remove(id);
                continue;
            }
            dispatchRide(id, minute);
        }
    }

    public void removeWaitingRide(String id) { waitingQueue.remove(id); }
    public List<String> getWaitingRideIds() { return waitingQueue.snapshot(); }

    public double getAverageWaitMinutes() {
        return totalDispatchedCount == 0 ? 0.0 : (double) totalWaitMinutes / totalDispatchedCount;
    }

    public int getTotalDispatchedCount() { return totalDispatchedCount; }

    private double calculateFallbackFare(RideRequest request) {
        return 5.0 + request.getTripDistanceKm() * 2.0;
    }
}
