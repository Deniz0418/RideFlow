package rideflow.booking;

/**
 * MEMBER 2 — lifecycle status of a ride booking.
 *
 * <p>Active statuses represent bookings that have not yet reached a terminal
 * state ({@link #COMPLETED} or {@link #CANCELLED}).</p>
 */
public enum RideStatus {
    REQUESTED,
    QUEUED,
    ASSIGNED,
    EN_ROUTE,
    IN_PROGRESS,
    COMPLETED,
    CANCELLED;

    /**
     * Returns {@code true} for all non-terminal statuses so {@link RideService}
     * can prevent a passenger from holding multiple concurrent active rides.
     */
    public boolean isActive() {
        return this != COMPLETED && this != CANCELLED;
    }
}
