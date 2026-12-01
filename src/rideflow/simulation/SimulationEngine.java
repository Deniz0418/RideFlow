package rideflow.simulation;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import rideflow.booking.Ride;
import rideflow.booking.RideService;
import rideflow.booking.RideStatus;
import rideflow.dispatch.DispatchService;
import rideflow.finance.PaymentMethod;
import rideflow.finance.PaymentResult;
import rideflow.finance.PaymentService;
import rideflow.fleet.FleetManager;
import rideflow.model.Driver;
import rideflow.model.Location;
import rideflow.model.Passenger;
import rideflow.model.VehicleCategory;

/**
 * Coordinates booking, dispatch, fleet and finance on one simulation thread.
 * Travel is event-based: drivers do not move continuously between minutes.
 * Their locations update only when they reach a pickup or complete a journey.
 */
public final class SimulationEngine {
    private final SimulationClock clock;
    private final JourneySimulator journeys;
    private final FleetManager fleet;
    private final RideService rides;
    private final DispatchService dispatch;
    private final PaymentService payments;
    private final PaymentMethod defaultPaymentMethod;

    private final Map<String, PaymentMethod> paymentMethods = new LinkedHashMap<>();
    private final Map<String, Integer> pickupDueAt = new LinkedHashMap<>();
    private final Map<String, Integer> completionDueAt = new LinkedHashMap<>();
    private final Map<String, Ride> pendingPayments = new LinkedHashMap<>();
    private final Map<String, Ride> pendingCancellationFees = new LinkedHashMap<>();
    private final Map<String, String> paymentErrors = new LinkedHashMap<>();
    private final java.util.Set<String> initialFareAttempted = new java.util.HashSet<>();
    private final java.util.Set<String> initialCancellationAttempted = new java.util.HashSet<>();

    public SimulationEngine(SimulationClock clock, JourneySimulator journeys, FleetManager fleet,
            RideService rides, DispatchService dispatch, PaymentService payments,
            PaymentMethod defaultPaymentMethod) {
        this.clock = Objects.requireNonNull(clock, "Clock");
        this.journeys = Objects.requireNonNull(journeys, "Journeys");
        this.fleet = Objects.requireNonNull(fleet, "Fleet");
        this.rides = Objects.requireNonNull(rides, "Rides");
        this.dispatch = Objects.requireNonNull(dispatch, "Dispatch");
        this.payments = Objects.requireNonNull(payments, "Payments");
        this.defaultPaymentMethod = Objects.requireNonNull(defaultPaymentMethod, "Default payment method");
    }

    public int now() { return clock.now(); }
    public String timeLabel() { return clock.timeLabel(); }
    public Map<String, String> getPaymentErrors() { return Map.copyOf(paymentErrors); }

    public Ride submitRide(Passenger passenger, Location pickup, Location destination,
            int partySize, VehicleCategory category) {
        return submitRide(passenger, pickup, destination, partySize, category, defaultPaymentMethod);
    }

    public Ride submitRide(Passenger passenger, Location pickup, Location destination,
            int partySize, VehicleCategory category, PaymentMethod paymentMethod) {
        Objects.requireNonNull(paymentMethod, "Payment method");
        journeys.travelMinutes(pickup, destination);
        for (Driver driver : fleet.getEligibleDrivers(partySize, category)) {
            journeys.travelMinutes(driver.getLocation(), pickup);
        }
        Ride ride = rides.requestRide(passenger, pickup, destination, partySize, category, clock.now());
        paymentMethods.put(ride.getId(), paymentMethod);
        dispatch.dispatchRide(ride.getId(), clock.now());
        settleCurrentMinute();
        return ride;
    }

    /**
     * Advances the clock to scheduled pickup/completion events, with no intermediate driver movement.
     */
    public void advanceMinutes(int minutes) {
        if (minutes < 0 || minutes > Integer.MAX_VALUE - clock.now()) {
            throw new IllegalArgumentException("Invalid number of minutes");
        }
        int targetMinute = clock.now() + minutes;
        settleCurrentMinute();

        while (true) {
            Integer nextEvent = nextEventAtOrBefore(targetMinute);
            if (nextEvent == null) break;
            clock.advanceTo(nextEvent);
            settleCurrentMinute();
        }

        clock.advanceTo(targetMinute);
        settleCurrentMinute();
    }

    /**
     * Cancels before pickup, releases any reservation, and charges the configured pre-pickup fee.
     */
    public Ride cancelRide(String rideId) {
        Ride ride = rides.getRide(rideId);
        boolean cancellationFeeDue = ride.getAssignedAt() >= 0 && ride.getPickupAt() < 0;

        // Booking validates cancellation before the simulation changes queue/fleet state.
        rides.cancelRide(rideId, clock.now());
        dispatch.removeWaitingRide(rideId);
        pickupDueAt.remove(rideId);
        completionDueAt.remove(rideId);

        if (ride.getDriver() != null) {
            fleet.releaseDriver(ride.getDriver().getId(), rideId, clock.now());
        }

        if (cancellationFeeDue) {
            pendingCancellationFees.put(rideId, ride);
        } else {
            paymentMethods.remove(rideId);
        }

        settleCurrentMinute();
        return ride;
    }

    /**
     * Sets a driver's online state and immediately retries the waiting queue.
     */
    public void setDriverOnline(String driverId, boolean online) {
        fleet.setDriverOnline(driverId, online, clock.now());
        settleCurrentMinute();
    }

    /**
     * Call after registering or relocating a driver through FleetManager.
     */
    public void refreshDispatch() { settleCurrentMinute(); }

    /**
     * Explicit retry action used by the console after a wallet top-up or payment-service recovery.
     */
    public void retryPendingPayments() {
        for (Ride ride : List.copyOf(pendingPayments.values())) {
            String id = ride.getId();
            PaymentMethod method = paymentMethods.getOrDefault(id, defaultPaymentMethod);
            try {
                PaymentResult previous = payments.getResults().get(id);
                PaymentResult result = previous == null
                        ? payments.processPayment(ride, method, clock.now())
                        : payments.retryPayment(ride, method, clock.now());
                if (result.success()) {
                    pendingPayments.remove(id);
                    paymentMethods.remove(id);
                    paymentErrors.remove(id);
                    initialFareAttempted.remove(id);
                } else {
                    paymentErrors.put(id, result.message());
                }
            } catch (RuntimeException exception) {
                paymentErrors.put(id, exception.toString());
            }
        }

        for (Ride ride : List.copyOf(pendingCancellationFees.values())) {
            String id = ride.getId();
            PaymentMethod method = paymentMethods.getOrDefault(id, defaultPaymentMethod);
            try {
                PaymentResult result = payments.retryCancellationFee(ride, method, clock.now());
                if (result.success()) {
                    pendingCancellationFees.remove(id);
                    paymentMethods.remove(id);
                    paymentErrors.remove(id);
                    initialCancellationAttempted.remove(id);
                } else {
                    paymentErrors.put(id, result.message());
                }
            } catch (RuntimeException exception) {
                paymentErrors.put(id, exception.toString());
            }
        }
    }

    /**
     * Runs all events due at the current minute and drains any newly available dispatch work.
     */
    private void settleCurrentMinute() {
        while (true) {
            boolean progressed = false;

            // Drivers arrive at pickup in one event; there is no per-minute interpolation.
            for (Ride ride : rides.listRides()) {
                if (ride.getStatus() != RideStatus.EN_ROUTE) continue;
                Integer due = pickupDueAt.get(ride.getId());
                if (due == null || due > clock.now()) continue;

                Driver driver = ride.getDriver();
                fleet.moveDriver(driver.getId(), ride.getId(), ride.getRequest().getPickup());
                pickupDueAt.remove(ride.getId());
                rides.startRide(ride.getId(), clock.now());
                int journeyMinutes = journeys.travelMinutes(
                        ride.getRequest().getPickup(), ride.getRequest().getDestination());
                completionDueAt.put(ride.getId(), Math.addExact(clock.now(), journeyMinutes));
                progressed = true;
            }

            // The driver reaches the destination only when the completion event fires.
            for (Ride ride : rides.listRides()) {
                if (ride.getStatus() != RideStatus.IN_PROGRESS) continue;
                Integer due = completionDueAt.get(ride.getId());
                if (due == null || due > clock.now()) continue;

                Driver driver = ride.getDriver();
                fleet.moveDriver(driver.getId(), ride.getId(), ride.getRequest().getDestination());
                completionDueAt.remove(ride.getId());
                finish(ride);
                progressed = true;
            }

            // Dispatch has reserved the driver; schedule the pickup-arrival event once.
            for (Ride ride : rides.listRides()) {
                if (ride.getStatus() != RideStatus.ASSIGNED) continue;
                Driver driver = ride.getDriver();
                if (!ride.getId().equals(driver.getAssignedRideId())) {
                    throw new IllegalStateException("Assignment must reserve the driver first");
                }
                rides.markEnRoute(ride.getId(), clock.now());
                int pickupMinutes = journeys.travelMinutes(driver.getLocation(), ride.getRequest().getPickup());
                pickupDueAt.put(ride.getId(), Math.addExact(clock.now(), pickupMinutes));
                progressed = true;
            }

            // A completion may have freed a driver; retry the FIFO queue immediately.
            dispatch.retryWaitingQueue(clock.now());

            boolean assignedWaitingForScheduling = rides.listRides().stream()
                    .anyMatch(ride -> ride.getStatus() == RideStatus.ASSIGNED);
            boolean eventDueNow = hasEventDueAtOrBefore(clock.now());
            if (!progressed && !assignedWaitingForScheduling && !eventDueNow) break;
        }

        processInitialFarePayments();
        processInitialCancellationFees();
    }

    private void finish(Ride ride) {
        rides.completeRide(ride.getId(), clock.now());
        if (!fleet.completeAssignment(ride.getDriver().getId(), ride.getId(), clock.now())) {
            throw new IllegalStateException("Completed ride did not own its driver's reservation");
        }
        pendingPayments.putIfAbsent(ride.getId(), ride);
    }

    /**
     * First attempt is automatic; a declined/exceptional result remains for an explicit retry.
     */
    private void processInitialFarePayments() {
        for (Ride ride : List.copyOf(pendingPayments.values())) {
            String id = ride.getId();
            if (!initialFareAttempted.add(id)) continue;
            PaymentMethod method = paymentMethods.getOrDefault(id, defaultPaymentMethod);
            try {
                PaymentResult result = payments.processPayment(ride, method, clock.now());
                if (result.success()) {
                    pendingPayments.remove(id);
                    paymentMethods.remove(id);
                    paymentErrors.remove(id);
                } else {
                    paymentErrors.put(id, result.message());
                }
            } catch (RuntimeException exception) {
                paymentErrors.put(id, exception.toString());
            }
        }
    }

    private void processInitialCancellationFees() {
        for (Ride ride : List.copyOf(pendingCancellationFees.values())) {
            String id = ride.getId();
            if (!initialCancellationAttempted.add(id)) continue;
            PaymentMethod method = paymentMethods.getOrDefault(id, defaultPaymentMethod);
            try {
                PaymentResult result = payments.chargeCancellationFee(ride, method, clock.now());
                if (result.success()) {
                    pendingCancellationFees.remove(id);
                    paymentMethods.remove(id);
                    paymentErrors.remove(id);
                } else {
                    paymentErrors.put(id, result.message());
                }
            } catch (RuntimeException exception) {
                paymentErrors.put(id, exception.toString());
            }
        }
    }

    private Integer nextEventAtOrBefore(int targetMinute) {
        Integer next = null;
        for (int due : pickupDueAt.values()) {
            if (due <= targetMinute && (next == null || due < next)) next = due;
        }
        for (int due : completionDueAt.values()) {
            if (due <= targetMinute && (next == null || due < next)) next = due;
        }
        return next;
    }

    private boolean hasEventDueAtOrBefore(int minute) {
        return pickupDueAt.values().stream().anyMatch(due -> due <= minute)
                || completionDueAt.values().stream().anyMatch(due -> due <= minute);
    }
}
