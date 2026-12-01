package rideflow.simulation;

import java.util.Objects;
import rideflow.model.Location;

/**
 * Calculates deterministic travel durations; driver positions change only at journey events.
 */
public final class JourneySimulator {
    private final double speedKmPerHour;

    public JourneySimulator() { this(30.0); }

    public JourneySimulator(double speedKmPerHour) {
        if (!Double.isFinite(speedKmPerHour) || speedKmPerHour <= 0 || speedKmPerHour / 60 == 0) {
            throw new IllegalArgumentException("Speed must be finite and positive");
        }
        this.speedKmPerHour = speedKmPerHour;
    }

    public double getSpeedKmPerHour() { return speedKmPerHour; }

    /**
     * Returns the whole simulated minutes needed to travel between two points.
     */
    public int travelMinutes(Location from, Location to) {
        Objects.requireNonNull(from, "Origin");
        Objects.requireNonNull(to, "Destination");
        double distance = from.distanceTo(to);
        if (distance == 0) return 0;
        double minutes = Math.ceil(distance / (speedKmPerHour / 60));
        if (!Double.isFinite(minutes) || minutes > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("Journey is too long");
        }
        return (int) Math.max(1, minutes);
    }
}
