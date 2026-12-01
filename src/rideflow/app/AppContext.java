package rideflow.app;

import java.util.Objects;
import rideflow.booking.RideService;
import rideflow.dispatch.DispatchService;
import rideflow.dispatch.NearestDriverStrategy;
import rideflow.finance.AnalyticsService;
import rideflow.finance.CashPayment;
import rideflow.finance.PaymentMethod;
import rideflow.finance.PaymentService;
import rideflow.finance.PricingService;
import rideflow.finance.SurgePricing;
import rideflow.fleet.FleetManager;
import rideflow.fleet.UserDirectory;
import rideflow.model.Driver;
import rideflow.model.EconomyVehicle;
import rideflow.model.Location;
import rideflow.model.Passenger;
import rideflow.model.PremiumVehicle;
import rideflow.model.XLVehicle;
import rideflow.simulation.JourneySimulator;
import rideflow.simulation.SimulationClock;
import rideflow.simulation.SimulationEngine;

/**
 * MEMBER 2 — application composition root.
 *
 * <p>Instantiates exactly one shared instance of every service across all four
 * team modules and connects them consistently. Provides {@link #withDemoData()}
 * for repeatable interactive demonstrations.</p>
 */
public final class AppContext {
    public final UserDirectory users;
    public final FleetManager fleet;
    public final RideService rides;
    public final DispatchService dispatch;
    public final PaymentService payments;
    public final SimulationClock clock;
    public final SimulationEngine simulation;

    public final PricingService pricing;
    public final JourneySimulator journeys;
    public final AnalyticsService analytics;

    public AppContext() {
        this(new CashPayment());
    }

    public AppContext(PaymentMethod defaultPaymentMethod) {
        Objects.requireNonNull(defaultPaymentMethod, "Default payment method must not be null");

        this.users = new UserDirectory();
        this.fleet = new FleetManager(users);
        this.clock = new SimulationClock();
        this.journeys = new JourneySimulator();
        this.rides = new RideService(users);
        this.pricing = new PricingService(new SurgePricing());
        this.payments = new PaymentService();
        this.dispatch = new DispatchService(fleet, rides, new NearestDriverStrategy(), pricing);
        this.simulation = new SimulationEngine(
                clock, journeys, fleet, rides, dispatch, payments, defaultPaymentMethod);
        this.analytics = new AnalyticsService(rides, fleet, payments);
    }

    /**
     * Builds a wired context populated with repeatable demo passengers and
     * drivers across all three vehicle categories (ECONOMY, PREMIUM, XL).
     */
    public static AppContext withDemoData() {
        AppContext ctx = new AppContext(new CashPayment());

        ctx.users.registerPassenger(new Passenger("P001", "Alice", "9001-0001"));
        ctx.users.registerPassenger(new Passenger("P002", "Bob", "9001-0002"));
        ctx.users.registerPassenger(new Passenger("P003", "Charlie", "9001-0003"));

        ctx.fleet.registerDriver(new Driver("D001", "Alex", new EconomyVehicle("SGA-1001"), new Location(0, 0)));
        ctx.fleet.registerDriver(new Driver("D002", "Ben", new EconomyVehicle("SGA-1002"), new Location(3, 2)));
        ctx.fleet.registerDriver(new Driver("D003", "Clara", new PremiumVehicle("SGB-2001"), new Location(1, 4)));
        ctx.fleet.registerDriver(new Driver("D004", "David", new XLVehicle("SGC-3001"), new Location(2, 1)));

        // Drivers begin OFFLINE by Member 1's rule; bring them online via SimulationEngine.
        ctx.simulation.setDriverOnline("D001", true);
        ctx.simulation.setDriverOnline("D002", true);
        ctx.simulation.setDriverOnline("D003", true);
        ctx.simulation.setDriverOnline("D004", true);

        return ctx;
    }
}
