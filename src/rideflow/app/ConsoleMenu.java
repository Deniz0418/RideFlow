package rideflow.app;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Scanner;
import rideflow.booking.Ride;
import rideflow.dispatch.BalancedMatchingStrategy;
import rideflow.dispatch.NearestDriverStrategy;
import rideflow.finance.CardPayment;
import rideflow.finance.CashPayment;
import rideflow.finance.PaymentMethod;
import rideflow.finance.StandardPricing;
import rideflow.finance.SurgePricing;
import rideflow.finance.WalletPayment;
import rideflow.model.Driver;
import rideflow.model.EconomyVehicle;
import rideflow.model.Location;
import rideflow.model.Passenger;
import rideflow.model.PremiumVehicle;
import rideflow.model.Vehicle;
import rideflow.model.VehicleCategory;
import rideflow.model.XLVehicle;

/**
 * MEMBER 2 — interactive command-line interface for RideFlow.
 *
 * <p>Routes booking submissions, cancellations, time advancement, and driver
 * availability changes through {@code SimulationEngine} so all modules remain
 * synchronized. Uses safe line-based parsing to prevent input crashes.</p>
 */
public final class ConsoleMenu {
    private final AppContext app;
    private final Scanner in;

    private final CardPayment demoCard = CardPayment.demoCard();
    private final WalletPayment demoWallet = WalletPayment.demoWallet();

    public ConsoleMenu(AppContext app, Scanner in) {
        this.app = Objects.requireNonNull(app, "AppContext must not be null");
        this.in = Objects.requireNonNull(in, "Scanner must not be null");
    }

    public void start() {
        boolean running = true;
        System.out.println("=================================================");
        System.out.println("      RideFlow Ride-Sharing Simulation (CLI)     ");
        System.out.println("=================================================");

        while (running) {
            printMenu();
            int choice = readInt("Select an option (0-10): ");
            try {
                switch (choice) {
                    case 1 -> handleRequestRide();
                    case 2 -> handleListRides();
                    case 3 -> handleFindRide();
                    case 4 -> handleCancelRide();
                    case 5 -> handleAdvanceTime();
                    case 6 -> handleRegisterUserOrDriver();
                    case 7 -> handleToggleDriverOnline();
                    case 8 -> handleSwitchStrategies();
                    case 9 -> handleViewAnalyticsAndStatus();
                    case 10 -> handlePaymentMaintenance();
                    case 0 -> {
                        running = false;
                        System.out.println("Exiting RideFlow. Goodbye!");
                    }
                    default -> System.out.println("Invalid option. Please enter a number from 0 to 10.");
                }
            } catch (Exception e) {
                System.out.println("[Action Rejected] " + e.getMessage());
            }
            System.out.println();
        }
    }

    private void printMenu() {
        System.out.println("Simulation Time: " + app.simulation.timeLabel()
                + " (t = " + app.simulation.now() + " min)");
        System.out.println("-------------------------------------------------");
        System.out.println(" 1. Request a New Ride");
        System.out.println(" 2. List All Rides");
        System.out.println(" 3. Find Ride Details & Timestamps");
        System.out.println(" 4. Cancel a Ride");
        System.out.println(" 5. Advance Simulation Time");
        System.out.println(" 6. Register Passenger or Driver");
        System.out.println(" 7. Set Driver Online / Offline");
        System.out.println(" 8. Switch Matching or Pricing Strategy");
        System.out.println(" 9. View Operational Analytics & Fleet Status");
        System.out.println("10. Payment Maintenance (Errors / Retry / Wallet)");
        System.out.println(" 0. Exit");
        System.out.println("-------------------------------------------------");
    }

    private void handleRequestRide() {
        System.out.println("--- Request a New Ride ---");
        String passengerId = readNonEmpty("Passenger ID (demo: P001, P002, P003): ");
        Passenger passenger;
        if (app.users.findUser(passengerId).isPresent()) {
            passenger = app.users.getPassenger(passengerId);
            System.out.println("Using registered passenger: " + passenger.getId() + " (" + passenger.getName() + ")");
        } else {
            String name = readNonEmpty("Passenger not found. Enter name to register: ");
            passenger = new Passenger(passengerId, name);
            app.users.registerPassenger(passenger);
            System.out.println("Registered new passenger: " + passenger.getId());
        }

        double pickupX = readDouble("Pickup X coordinate (km): ");
        double pickupY = readDouble("Pickup Y coordinate (km): ");
        double destX = readDouble("Destination X coordinate (km): ");
        double destY = readDouble("Destination Y coordinate (km): ");
        int partySize = readInt("Party size (1-6; 5-6 requires XL): ");
        VehicleCategory category = readCategory();
        PaymentMethod method = readPaymentMethod();

        Ride ride = app.simulation.submitRide(
                passenger,
                new Location(pickupX, pickupY),
                new Location(destX, destY),
                partySize,
                category,
                method
        );
        System.out.println("Ride submitted successfully:");
        System.out.println(ride);
    }

    private void handleListRides() {
        System.out.println("--- All Rides ---");
        List<Ride> all = app.rides.listRides();
        if (all.isEmpty()) {
            System.out.println("No rides have been booked yet.");
            return;
        }
        for (Ride r : all) {
            System.out.println(r);
        }
    }

    private void handleFindRide() {
        String rideId = readNonEmpty("Enter Ride ID (e.g., R001): ");
        Ride ride = app.rides.getRide(rideId);
        System.out.println(ride);
        System.out.printf("Timestamps -> requested:%d | assigned:%d | pickup:%d | completed:%d | cancelled:%d%n",
                ride.getRequestedAt(), ride.getAssignedAt(),
                ride.getPickupAt(), ride.getCompletedAt(), ride.getCancelledAt());
    }

    private void handleCancelRide() {
        String rideId = readNonEmpty("Enter Ride ID to cancel (e.g., R001): ");
        Ride cancelled = app.simulation.cancelRide(rideId);
        System.out.println("Ride cancelled: " + cancelled);
    }

    private void handleAdvanceTime() {
        int minutes = readInt("Minutes to advance (e.g., 1 or 5): ");
        app.simulation.advanceMinutes(minutes);
        System.out.println("Clock advanced to " + app.simulation.timeLabel()
                + " (t = " + app.simulation.now() + " min).");
        handleListRides();
    }

    private void handleRegisterUserOrDriver() {
        System.out.println("1. Register Passenger   2. Register Driver");
        int sub = readInt("Choose (1-2): ");
        if (sub == 1) {
            String id = readNonEmpty("New Passenger ID (e.g., P004): ");
            String name = readNonEmpty("Passenger Name: ");
            app.users.registerPassenger(new Passenger(id, name));
            System.out.println("Passenger registered: " + id);
        } else if (sub == 2) {
            String id = readNonEmpty("New Driver ID (e.g., D005): ");
            String name = readNonEmpty("Driver Name: ");
            String plate = readNonEmpty("Vehicle Plate (e.g., SGD-4001): ");
            VehicleCategory category = readCategory();
            double x = readDouble("Initial X coordinate (km): ");
            double y = readDouble("Initial Y coordinate (km): ");

            Vehicle vehicle = switch (category) {
                case ECONOMY -> new EconomyVehicle(plate);
                case PREMIUM -> new PremiumVehicle(plate);
                case XL -> new XLVehicle(plate);
            };
            app.fleet.registerDriver(new Driver(id, name, vehicle, new Location(x, y)));
            app.simulation.setDriverOnline(id, true);
            System.out.println("Driver registered and brought ONLINE: " + id);
        } else {
            System.out.println("Invalid selection.");
        }
    }

    private void handleToggleDriverOnline() {
        String driverId = readNonEmpty("Enter Driver ID (e.g., D001): ");
        System.out.println("1. Set ONLINE (AVAILABLE)   2. Set OFFLINE");
        int action = readInt("Choose (1-2): ");
        if (action == 1) {
            app.simulation.setDriverOnline(driverId, true);
            System.out.println("Driver " + driverId + " is now ONLINE.");
        } else if (action == 2) {
            app.simulation.setDriverOnline(driverId, false);
            System.out.println("Driver " + driverId + " is now OFFLINE.");
        } else {
            System.out.println("Invalid selection.");
        }
    }

    private void handleSwitchStrategies() {
        System.out.println("1. Matching -> NearestDriverStrategy");
        System.out.println("2. Matching -> BalancedMatchingStrategy");
        System.out.println("3. Pricing  -> StandardPricing");
        System.out.println("4. Pricing  -> SurgePricing");
        int opt = readInt("Choose (1-4): ");
        switch (opt) {
            case 1 -> {
                app.dispatch.setStrategy(new NearestDriverStrategy());
                System.out.println("Matching strategy set to NearestDriverStrategy.");
            }
            case 2 -> {
                app.dispatch.setStrategy(new BalancedMatchingStrategy());
                System.out.println("Matching strategy set to BalancedMatchingStrategy.");
            }
            case 3 -> {
                app.pricing.setStrategy(new StandardPricing());
                System.out.println("Pricing strategy set to StandardPricing.");
            }
            case 4 -> {
                app.pricing.setStrategy(new SurgePricing());
                System.out.println("Pricing strategy set to SurgePricing.");
            }
            default -> System.out.println("Invalid selection.");
        }
    }

    private void handleViewAnalyticsAndStatus() {
        System.out.println(app.analytics.summary(app.simulation.now()));
        System.out.println("--- Registered Passengers ---");
        for (Passenger p : app.users.listPassengers()) {
            System.out.printf("  %s (%s)%n", p.getId(), p.getName());
        }
        System.out.println("--- Fleet Status ---");
        for (Driver d : app.fleet.listDrivers()) {
            System.out.printf("  %s (%s) | %s | %s | loc=%s | completed=%d | earnings=$%.2f%n",
                    d.getId(), d.getName(), d.getVehicle().getCategory(),
                    d.getStatus(), d.getLocation(), d.getCompletedRides(), d.getEarnings());
        }
        System.out.println("Waiting Queue: " + app.dispatch.getWaitingRideIds());
    }

    private void handlePaymentMaintenance() {
        System.out.printf("Demo Wallet Balance: $%.2f%n", demoWallet.getBalance());
        Map<String, String> errors = app.simulation.getPaymentErrors();
        if (errors.isEmpty()) {
            System.out.println("Pending payment exceptions: None");
        } else {
            System.out.println("Pending payment exceptions: " + errors);
        }
        System.out.println("1. Retry Pending Payments   2. Top Up Demo Wallet   0. Back");
        int opt = readInt("Choose (0-2): ");
        if (opt == 1) {
            app.simulation.retryPendingPayments();
            System.out.println("Retry executed. Remaining errors: " + app.simulation.getPaymentErrors().size());
        } else if (opt == 2) {
            double amount = readDouble("Top-up amount ($): ");
            demoWallet.topUp(amount);
            System.out.printf("Wallet topped up. New balance: $%.2f%n", demoWallet.getBalance());
        }
    }

    private int readInt(String prompt) {
        while (true) {
            System.out.print(prompt);
            try {
                return Integer.parseInt(in.nextLine().trim());
            } catch (NumberFormatException e) {
                System.out.println("Invalid integer. Please try again.");
            }
        }
    }

    private double readDouble(String prompt) {
        while (true) {
            System.out.print(prompt);
            try {
                return Double.parseDouble(in.nextLine().trim());
            } catch (NumberFormatException e) {
                System.out.println("Invalid number. Please try again (e.g., 2.5).");
            }
        }
    }

    private String readNonEmpty(String prompt) {
        while (true) {
            System.out.print(prompt);
            String s = in.nextLine().trim();
            if (!s.isEmpty()) return s;
            System.out.println("Input cannot be blank. Please try again.");
        }
    }

    private VehicleCategory readCategory() {
        while (true) {
            System.out.println("Vehicle Category: 1. ECONOMY (max 4)  2. PREMIUM (max 4)  3. XL (max 6)");
            int c = readInt("Choose category (1-3): ");
            switch (c) {
                case 1 -> { return VehicleCategory.ECONOMY; }
                case 2 -> { return VehicleCategory.PREMIUM; }
                case 3 -> { return VehicleCategory.XL; }
                default -> System.out.println("Please enter 1, 2, or 3.");
            }
        }
    }

    private PaymentMethod readPaymentMethod() {
        while (true) {
            System.out.printf("Payment Method: 1. Cash  2. Demo Card  3. Demo Wallet ($%.2f)%n",
                    demoWallet.getBalance());
            int c = readInt("Choose payment method (1-3): ");
            switch (c) {
                case 1 -> { return new CashPayment(); }
                case 2 -> { return demoCard; }
                case 3 -> { return demoWallet; }
                default -> System.out.println("Please enter 1, 2, or 3.");
            }
        }
    }
}
