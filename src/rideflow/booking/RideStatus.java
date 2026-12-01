package rideflow.booking;

/**
 * Lifecycle status of a ride booking.
 *
 * Active statuses represent bookings that have not yet reached a terminal
 * state (COMPLETED or CANCELLED).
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
     * Returns true for all non-terminal statuses so RideService
     * can prevent a passenger from holding multiple concurrent active rides.
     */
    public boolean isActive() {
        return this != COMPLETED && this != CANCELLED;
    }
}
