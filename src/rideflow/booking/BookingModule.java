package rideflow.booking;

import rideflow.fleet.UserDirectory;
import rideflow.model.Driver;
import rideflow.model.EconomyVehicle;
import rideflow.model.Location;
import rideflow.model.Passenger;
import rideflow.model.VehicleCategory;

/**
 * MEMBER 2 — Ride Booking and Console verification suite.
 *
 * <p>Run {@link #main(String[])} to verify booking validation, lifecycle
 * transitions, timestamp invariants, single-active-ride conflict checks, and
 * cancellation boundaries independently of the interactive console.</p>
 */
public final class BookingModule {

    private static int passed = 0;
    private static int failed = 0;

    private BookingModule() {}

    public static void main(String[] args) {
        System.out.println("=== RideFlow Member 2: Booking Module Verification ===");

        testFullRideLifecycleAndTimestamps();
        testPartySizeAndVehicleCategoryRules();
        testSingleActiveRidePerPassengerRule();
        testCancellationBoundaries();
        testInvalidTransitionsAndBackwardsTime();

        System.out.printf("=== Summary: %d passed, %d failed ===%n", passed, failed);
        if (failed > 0) {
            throw new AssertionError("One or more Member 2 booking verification checks failed.");
        }
    }

    private static void testFullRideLifecycleAndTimestamps() {
        UserDirectory users = new UserDirectory();
        Passenger alice = new Passenger("P001", "Alice");
        users.registerPassenger(alice);

        RideService service = new RideService(users);
        Driver driver = new Driver("D001", "Alex", new EconomyVehicle("SGA-1001"), new Location(0, 0));

        Ride ride = service.requestRide(alice, new Location(0, 0), new Location(3, 4),
                2, VehicleCategory.ECONOMY, 5);
        check("Initial status is REQUESTED", ride.getStatus() == RideStatus.REQUESTED);
        check("Trip distance is 5.0 km", Math.abs(ride.getRequest().getTripDistanceKm() - 5.0) < 1e-9);
        check("RequestedAt recorded as 5", ride.getRequestedAt() == 5);
        check("Unset timestamps default to -1",
                ride.getAssignedAt() == -1 && ride.getPickupAt() == -1
                        && ride.getCompletedAt() == -1 && ride.getCancelledAt() == -1);

        service.queueRide(ride.getId(), 6);
        check("Status transitions to QUEUED", ride.getStatus() == RideStatus.QUEUED);

        service.assignDriver(ride.getId(), driver, 14.50, 8);
        check("Status transitions to ASSIGNED", ride.getStatus() == RideStatus.ASSIGNED);
        check("AssignedAt recorded as 8", ride.getAssignedAt() == 8);
        check("Quoted fare recorded as 14.50", Math.abs(ride.getQuotedFare() - 14.50) < 1e-9);

        service.markEnRoute(ride.getId(), 8);
        check("Status transitions to EN_ROUTE", ride.getStatus() == RideStatus.EN_ROUTE);

        service.startRide(ride.getId(), 12);
        check("Status transitions to IN_PROGRESS", ride.getStatus() == RideStatus.IN_PROGRESS);
        check("PickupAt recorded as 12", ride.getPickupAt() == 12);

        service.completeRide(ride.getId(), 22);
        check("Status transitions to COMPLETED", ride.getStatus() == RideStatus.COMPLETED);
        check("CompletedAt recorded as 22", ride.getCompletedAt() == 22);
        check("Completed ride is no longer active", !ride.getStatus().isActive());
    }

    private static void testPartySizeAndVehicleCategoryRules() {
        UserDirectory users = new UserDirectory();
        Passenger bob = new Passenger("P002", "Bob");
        users.registerPassenger(bob);
        RideService service = new RideService(users);

        expectException("Reject party size 0", IllegalArgumentException.class, () ->
                service.requestRide(bob, new Location(0, 0), new Location(1, 1), 0, VehicleCategory.ECONOMY, 0));

        expectException("Reject party size 7", IllegalArgumentException.class, () ->
                service.requestRide(bob, new Location(0, 0), new Location(1, 1), 7, VehicleCategory.XL, 0));

        expectException("Reject 5 passengers in ECONOMY", IllegalArgumentException.class, () ->
                service.requestRide(bob, new Location(0, 0), new Location(1, 1), 5, VehicleCategory.ECONOMY, 0));

        expectException("Reject 6 passengers in PREMIUM", IllegalArgumentException.class, () ->
                service.requestRide(bob, new Location(0, 0), new Location(1, 1), 6, VehicleCategory.PREMIUM, 0));

        Ride xlRide = service.requestRide(bob, new Location(0, 0), new Location(2, 0), 6, VehicleCategory.XL, 1);
        check("Accept 6 passengers in XL", xlRide.getRequest().getCategory() == VehicleCategory.XL);
    }

    private static void testSingleActiveRidePerPassengerRule() {
        UserDirectory users = new UserDirectory();
        Passenger p1 = new Passenger("P001", "Alice");
        users.registerPassenger(p1);
        RideService service = new RideService(users);

        Ride first = service.requestRide(p1, new Location(0, 0), new Location(2, 2), 1, VehicleCategory.ECONOMY, 0);
        expectException("Block second concurrent active ride for same passenger", IllegalStateException.class, () ->
                service.requestRide(p1, new Location(1, 1), new Location(3, 3), 1, VehicleCategory.ECONOMY, 1));

        service.cancelRide(first.getId(), 2);
        Ride second = service.requestRide(p1, new Location(1, 1), new Location(3, 3), 1, VehicleCategory.ECONOMY, 3);
        check("Allow new ride after previous ride is cancelled", second.getId().equals("R002"));
    }

    private static void testCancellationBoundaries() {
        UserDirectory users = new UserDirectory();
        Passenger p1 = new Passenger("P001", "Alice");
        users.registerPassenger(p1);
        RideService service = new RideService(users);
        Driver driver = new Driver("D001", "Alex", new EconomyVehicle("SGA-1001"), new Location(0, 0));

        Ride r1 = service.requestRide(p1, new Location(0, 0), new Location(4, 0), 2, VehicleCategory.ECONOMY, 0);
        service.assignDriver(r1.getId(), driver, 12.0, 1);
        service.markEnRoute(r1.getId(), 1);
        service.cancelRide(r1.getId(), 2);
        check("Allow cancellation during EN_ROUTE", r1.getStatus() == RideStatus.CANCELLED && r1.getCancelledAt() == 2);

        Ride r2 = service.requestRide(p1, new Location(0, 0), new Location(4, 0), 2, VehicleCategory.ECONOMY, 5);
        service.assignDriver(r2.getId(), driver, 12.0, 5);
        service.markEnRoute(r2.getId(), 5);
        service.startRide(r2.getId(), 7);
        expectException("Refuse cancellation once IN_PROGRESS", IllegalStateException.class, () ->
                service.cancelRide(r2.getId(), 8));
    }

    private static void testInvalidTransitionsAndBackwardsTime() {
        UserDirectory users = new UserDirectory();
        Passenger p1 = new Passenger("P001", "Alice");
        users.registerPassenger(p1);
        RideService service = new RideService(users);
        Driver driver = new Driver("D001", "Alex", new EconomyVehicle("SGA-1001"), new Location(0, 0));

        Ride r = service.requestRide(p1, new Location(0, 0), new Location(1, 0), 1, VehicleCategory.ECONOMY, 10);

        expectException("Reject backwards assignment time", IllegalArgumentException.class, () ->
                service.assignDriver(r.getId(), driver, 8.0, 9));

        expectException("Reject starting trip before EN_ROUTE", IllegalStateException.class, () ->
                service.startRide(r.getId(), 11));

        expectException("Reject unknown ride ID lookup", IllegalArgumentException.class, () ->
                service.getRide("R999"));
    }

    private static void check(String label, boolean condition) {
        if (condition) {
            passed++;
            System.out.println("  [PASS] " + label);
        } else {
            failed++;
            System.out.println("  [FAIL] " + label);
        }
    }

    private static void expectException(String label, Class<? extends Throwable> expected, Runnable action) {
        try {
            action.run();
            failed++;
            System.out.println("  [FAIL] " + label + " (no exception thrown)");
        } catch (Throwable t) {
            if (expected.isInstance(t)) {
                passed++;
                System.out.println("  [PASS] " + label);
            } else {
                failed++;
                System.out.println("  [FAIL] " + label + " (unexpected " + t.getClass().getSimpleName() + ")");
            }
        }
    }
}
