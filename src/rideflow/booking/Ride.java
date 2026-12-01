package rideflow.booking;

import java.util.Locale;
import java.util.Objects;
import rideflow.model.Driver;

/**
 * MEMBER 2 — ride booking entity owning lifecycle state and event timestamps.
 *
 * <p>Enforces legal state transitions and monotonic simulated timestamps
 * ({@code requestedAt}, {@code assignedAt}, {@code pickupAt},
 * {@code completedAt}, {@code cancelledAt}), using {@code -1} for events that
 * have not occurred.</p>
 */
public final class Ride {
    private final String id;
    private final RideRequest request;
    private RideStatus status;
    private Driver driver;
    private double quotedFare;

    private final int requestedAt;
    private int assignedAt = -1;
    private int pickupAt = -1;
    private int completedAt = -1;
    private int cancelledAt = -1;

    public Ride(String id, RideRequest request, int minute) {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("Ride ID must not be blank");
        }
        if (minute < 0) {
            throw new IllegalArgumentException("Requested minute cannot be negative: " + minute);
        }
        this.id = id.strip();
        this.request = Objects.requireNonNull(request, "RideRequest must not be null");
        this.status = RideStatus.REQUESTED;
        this.driver = null;
        this.quotedFare = 0.0;
        this.requestedAt = minute;
    }

    public String getId() { return id; }
    public RideRequest getRequest() { return request; }
    public RideStatus getStatus() { return status; }
    public Driver getDriver() { return driver; }
    public double getQuotedFare() { return quotedFare; }
    public int getRequestedAt() { return requestedAt; }
    public int getAssignedAt() { return assignedAt; }
    public int getPickupAt() { return pickupAt; }
    public int getCompletedAt() { return completedAt; }
    public int getCancelledAt() { return cancelledAt; }

    /** Transitions REQUESTED or QUEUED -> QUEUED, rejecting backwards timestamps. */
    void queue(int minute) {
        requireNonBackwards(minute, requestedAt, "queue");
        if (status != RideStatus.REQUESTED && status != RideStatus.QUEUED) {
            throw new IllegalStateException("Cannot queue ride from status: " + status);
        }
        this.status = RideStatus.QUEUED;
    }

    /**
     * Compatibility bridge for DispatchService status updates while still
     * guarding against illegal transitions.
     */
    public void setStatus(RideStatus nextStatus) {
        Objects.requireNonNull(nextStatus, "Status must not be null");
        if (nextStatus == RideStatus.QUEUED && status == RideStatus.REQUESTED) {
            this.status = RideStatus.QUEUED;
        } else if (nextStatus == RideStatus.CANCELLED
                && (status == RideStatus.REQUESTED || status == RideStatus.QUEUED
                || status == RideStatus.ASSIGNED || status == RideStatus.EN_ROUTE)) {
            this.status = RideStatus.CANCELLED;
        } else if (nextStatus != this.status) {
            throw new IllegalStateException(
                    "Illegal direct status transition from " + status + " to " + nextStatus);
        }
    }

    /** Transitions REQUESTED or QUEUED -> ASSIGNED and records driver, fare, and minute. */
    public void assign(Driver driver, double fare, int minute) {
        Objects.requireNonNull(driver, "Driver must not be null");
        if (!Double.isFinite(fare) || fare < 0) {
            throw new IllegalArgumentException("Quoted fare must be finite and non-negative: " + fare);
        }
        requireNonBackwards(minute, requestedAt, "assign");
        if (status != RideStatus.REQUESTED && status != RideStatus.QUEUED) {
            throw new IllegalStateException("Cannot assign driver from status: " + status);
        }
        this.driver = driver;
        this.quotedFare = fare;
        this.assignedAt = minute;
        this.status = RideStatus.ASSIGNED;
    }

    /** Transitions ASSIGNED -> EN_ROUTE once SimulationEngine begins pickup travel. */
    void markEnRoute(int minute) {
        requireNonBackwards(minute, assignedAt, "markEnRoute");
        if (status != RideStatus.ASSIGNED) {
            throw new IllegalStateException("Cannot mark EN_ROUTE from status: " + status);
        }
        this.status = RideStatus.EN_ROUTE;
    }

    /** Transitions EN_ROUTE -> IN_PROGRESS and records the passenger pickup minute. */
    public void startTrip(int minute) {
        requireNonBackwards(minute, assignedAt, "startTrip");
        if (status != RideStatus.EN_ROUTE) {
            throw new IllegalStateException("Cannot start trip from status: " + status);
        }
        this.pickupAt = minute;
        this.status = RideStatus.IN_PROGRESS;
    }

    /** Transitions IN_PROGRESS -> COMPLETED and records the completion minute. */
    public void complete(int minute) {
        requireNonBackwards(minute, pickupAt, "complete");
        if (status != RideStatus.IN_PROGRESS) {
            throw new IllegalStateException("Cannot complete ride from status: " + status);
        }
        this.completedAt = minute;
        this.status = RideStatus.COMPLETED;
    }

    /**
     * Cancels the ride if and only if pickup has not occurred yet
     * ({@code REQUESTED}, {@code QUEUED}, {@code ASSIGNED}, or {@code EN_ROUTE}).
     */
    public void cancel(int minute) {
        int baseline = Math.max(requestedAt, assignedAt);
        requireNonBackwards(minute, baseline, "cancel");
        if (status != RideStatus.REQUESTED
                && status != RideStatus.QUEUED
                && status != RideStatus.ASSIGNED
                && status != RideStatus.EN_ROUTE) {
            throw new IllegalStateException("Cannot cancel ride from status: " + status);
        }
        this.cancelledAt = minute;
        this.status = RideStatus.CANCELLED;
    }

    private void requireNonBackwards(int minute, int minAllowed, String action) {
        if (minute < 0 || minute < minAllowed) {
            throw new IllegalArgumentException(
                    "Invalid minute for " + action + ": " + minute + " (expected >= " + minAllowed + ")");
        }
    }

    @Override
    public String toString() {
        String driverInfo = (driver == null) ? "Unassigned" : driver.getId() + " (" + driver.getName() + ")";
        return String.format(Locale.ROOT,
                "Ride[%s] | Status: %-11s | Passenger: %s | Driver: %s | %s (%d pax) | %.2f km | Fare: $%.2f",
                id,
                status,
                request.getPassenger().getId(),
                driverInfo,
                request.getCategory(),
                request.getPartySize(),
                request.getTripDistanceKm(),
                quotedFare);
    }
}
