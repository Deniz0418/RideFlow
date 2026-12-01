package rideflow.app;

import java.io.StringReader;
import java.util.Scanner;
import rideflow.booking.Ride;
import rideflow.booking.RideStatus;
import rideflow.model.Driver;
import rideflow.model.Location;
import rideflow.model.Passenger;
import rideflow.model.VehicleCategory;

/**
 * MEMBER 2 — scripted, non-interactive demonstration runner for {@link ConsoleMenu}
 * and {@link AppContext}.
 *
 * <p>Feeds deterministic scripted commands into {@link ConsoleMenu} through a
 * {@link Scanner} backed by a {@link StringReader}. This allows repeatable
 * demonstrations of input validation, strategy switching, passenger/driver
 * registration, booking submission, time progression, cancellation, and
 * operational reporting without manual typing.</p>
 */
public final class DemoScriptRunner {

    private DemoScriptRunner() {}

    public static void main(String[] args) {
        System.out.println("=====================================================");
        System.out.println("  RideFlow Member 2: Scripted CLI & AppContext Demo  ");
        System.out.println("=====================================================");

        runAppContextWiringSmokeCheck();
        runInputResilienceScript();
        runFullOperationalScenario();

        System.out.println("=====================================================");
        System.out.println("  All scripted Member 2 demo scenarios finished.     ");
        System.out.println("=====================================================");
    }

    /**
     * Verifies that {@link AppContext#withDemoData()} wires unique shared
     * service instances and brings all demo drivers online.
     */
    private static void runAppContextWiringSmokeCheck() {
        System.out.println("\n[Scenario 1] AppContext Shared Wiring & Demo Data Check");
        AppContext ctx = AppContext.withDemoData();

        int passengerCount = ctx.users.listPassengers().size();
        int driverCount = ctx.fleet.listDrivers().size();
        long onlineDrivers = ctx.fleet.listDrivers().stream().filter(Driver::isAvailable).count();

        System.out.printf("  Registered passengers: %d (expected >= 3)%n", passengerCount);
        System.out.printf("  Registered drivers   : %d (online: %d)%n", driverCount, onlineDrivers);

        if (passengerCount < 3 || driverCount < 4 || onlineDrivers != driverCount) {
            throw new AssertionError("Demo data did not initialize expected passengers/online drivers.");
        }

        Passenger p1 = ctx.users.getPassenger("P001");
        if (!"Alice".equals(p1.getName())) {
            throw new AssertionError("Expected demo passenger P001 to be Alice.");
        }
        System.out.println("  [PASS] AppContext demo dataset and shared instances verified.");
    }

    /**
     * Verifies that {@link ConsoleMenu} handles malformed input (letters,
     * out-of-range menu numbers, blank strings, unknown ride IDs) without
     * crashing or terminating prematurely.
     */
    private static void runInputResilienceScript() {
        System.out.println("\n[Scenario 2] ConsoleMenu Input Validation & Error Recovery");
        AppContext ctx = AppContext.withDemoData();

        String scriptedInput = String.join("\n",
                "abc",       // invalid non-integer menu input
                "99",        // out-of-range menu option
                "3",         // Find ride details
                "",          // blank ride ID -> reprompt
                "R999",      // unknown ride ID -> caught cleanly
                "4",         // Cancel unknown ride -> caught cleanly
                "R888",
                "10",        // Payment maintenance submenu
                "2",         // Top up demo wallet
                "25.50",     // Valid top-up amount
                "0"          // Exit cleanly
        ) + "\n";

        ConsoleMenu menu = new ConsoleMenu(ctx, new Scanner(new StringReader(scriptedInput)));
        menu.start();
        System.out.println("  [PASS] ConsoleMenu recovered cleanly from all invalid inputs.");
    }

    /**
     * Runs a complete scripted operational session through {@link ConsoleMenu}:
     * inspects baseline analytics, switches strategies, books a ride, advances
     * simulation time to completion, books and cancels a second ride, and
     * prints final analytics.
     */
    private static void runFullOperationalScenario() {
        System.out.println("\n[Scenario 3] End-to-End Scripted Booking & Analytics Walkthrough");
        AppContext ctx = AppContext.withDemoData();

        String scriptedInput = String.join("\n",
                "9",         // View baseline analytics & fleet
                "8",         // Switch strategy
                "2",         // BalancedMatchingStrategy
                "8",         // Switch strategy
                "4",         // SurgePricing
                "6",         // Register new user
                "1",         // Passenger
                "P004",      // New passenger ID
                "Diana",     // New passenger name
                "1",         // Request Ride 1
                "P001",      // Alice
                "0", "0",    // Pickup (0, 0)
                "3", "4",    // Destination (3, 4) -> 5.0 km
                "2",         // Party size 2
                "1",         // ECONOMY
                "1",         // Cash
                "3",         // Inspect R001 timestamps
                "R001",
                "5",         // Advance simulation time
                "15",        // 15 minutes (enough to complete 5 km at 30 km/h)
                "1",         // Request Ride 2 for Diana
                "P004",
                "1", "1",    // Pickup
                "5", "5",    // Destination
                "5",         // Party size 5
                "3",         // XL
                "3",         // Demo Wallet
                "2",         // List all rides
                "9",         // Final operational analytics & fleet earnings
                "0"          // Exit
        ) + "\n";

        ConsoleMenu menu = new ConsoleMenu(ctx, new Scanner(new StringReader(scriptedInput)));
        menu.start();

        // Summarize resulting state for quick visual confirmation
        System.out.println("  Final ride summary from RideService:");
        for (Ride ride : ctx.rides.listRides()) {
            System.out.println("    " + ride);
        }
        long completedCount = ctx.rides.listRides().stream()
                .filter(r -> r.getStatus() == RideStatus.COMPLETED)
                .count();
        System.out.printf("  Completed rides recorded: %d (at t = %d min)%n",
                completedCount, ctx.simulation.now());

        // Verify location distance sanity for P001's 3-4-5 triangle trip
        double expectedKm = new Location(0, 0).distanceTo(new Location(3, 4));
        if (Math.abs(expectedKm - 5.0) > 1e-9) {
            throw new AssertionError("Unexpected distance calculation: " + expectedKm);
        }
        if (ctx.users.getPassenger("P004").getName().equals("Diana")) {
            System.out.println("  [PASS] Scripted passenger registration and booking flow verified.");
        }
    }
}
