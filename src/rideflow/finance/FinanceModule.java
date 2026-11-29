package rideflow.finance;

import java.util.LinkedHashMap;
import java.util.Map;
import rideflow.booking.RideService;
import rideflow.fleet.FleetManager;
import rideflow.model.Driver;
import rideflow.model.EconomyVehicle;
import rideflow.model.Location;

/**
 * MEMBER 4 - factory for the finance objects plus a standalone verification
 * runner.
 *
 * <p>The rest of the application should obtain finance objects from here so
 * every module shares one pricing policy, one payment service (one revenue
 * ledger) and one analytics service:</p>
 * <pre>
 * PaymentService payments = FinanceModule.newPaymentService();
 * PricingService pricing  = FinanceModule.newPricingService();      // standard
 * // or FinanceModule.newSurgePricingService()                     // demand-based
 * PaymentMethod  method   = FinanceModule.newDemoWallet();          // default method
 * </pre>
 *
 * <p>Run {@code java rideflow.finance.FinanceModule} to execute the pricing,
 * payment, book-keeping and analytics checks without needing the console.</p>
 */
public final class FinanceModule {

    private FinanceModule() { }

    /** Standard pricing: base fare plus distance times the category rate. */
    public static PricingService newPricingService() {
        return new PricingService(new StandardPricing());
    }

    /** Surge pricing on top of the standard fare, driven by eligible-driver scarcity. */
    public static PricingService newSurgePricingService() {
        return new PricingService(new SurgePricing());
    }

    /** One revenue ledger per application; share this instance with the engine. */
    public static PaymentService newPaymentService() {
        return new PaymentService();
    }

    public static AnalyticsService newAnalyticsService(RideService rides, FleetManager fleet,
            PaymentService payments) {
        return new AnalyticsService(rides, fleet, payments);
    }

    /** Cash always succeeds; useful as a fallback default method. */
    public static PaymentMethod newDemoCash() { return new CashPayment(); }

    /** Demo wallet with a 100.00 balance. */
    public static PaymentMethod newDemoWallet() { return WalletPayment.demoWallet(); }

    /** Demo card with a 50.00 limit. */
    public static PaymentMethod newDemoCard() { return CardPayment.demoCard(); }

    // ------------------------------------------------------------------ self-test

    private static int checks;
    private static int failures;

    public static void main(String[] args) {
        System.out.println("=== RideFlow Member 4: Finance module verification ===");

        testStandardFares();
        testSurgePricing();
        testPaymentMethods();
        testPaymentBookKeeping();
        testCancellationFee();
        testAnalytics();
        testStrategyComparison();

        System.out.printf("%n=== %d checks, %d failed ===%n", checks, failures);
        if (failures > 0) System.exit(1);
    }

    private static void testStandardFares() {
        section("1. Standard fare calculation");
        PricingService pricing = newPricingService();
        expectMoney("Economy 10 km", 11.50, pricing.quote(10.0, rideflow.model.VehicleCategory.ECONOMY, -1));
        expectMoney("Premium 10 km", 16.50, pricing.quote(10.0, rideflow.model.VehicleCategory.PREMIUM, -1));
        expectMoney("XL 10 km", 19.50, pricing.quote(10.0, rideflow.model.VehicleCategory.XL, -1));
        expectMoney("Economy 0 km (base fare only)", 2.50,
                pricing.quote(0.0, rideflow.model.VehicleCategory.ECONOMY, -1));
        expectMoney("Premium beats Economy on the same trip", 16.50 - 11.50,
                pricing.quote(10.0, rideflow.model.VehicleCategory.PREMIUM, -1)
                        - pricing.quote(10.0, rideflow.model.VehicleCategory.ECONOMY, -1));
        expectThrows("Negative distance is rejected",
                () -> pricing.quote(-1.0, rideflow.model.VehicleCategory.ECONOMY, -1));
    }

    private static void testSurgePricing() {
        section("2. Demand-based surge pricing");
        SurgePricing surge = new SurgePricing();
        expectMoney("0 eligible drivers -> 2.50x", 2.50, surge.multiplierFor(0));
        expectMoney("1 eligible driver -> 1.60x", 1.60, surge.multiplierFor(1));
        expectMoney("2 eligible drivers -> 1.25x", 1.25, surge.multiplierFor(2));
        expectMoney("4 eligible drivers -> 1.10x", 1.10, surge.multiplierFor(4));
        expectMoney("5 eligible drivers -> 1.00x", 1.00, surge.multiplierFor(5));
        expectMoney("Unknown supply -> no surge", 1.00, surge.multiplierFor(PricingStrategy.UNKNOWN_ELIGIBLE));
        expectMoney("Surge applied to Economy 10 km", 28.75,
                surge.quote(10.0, rideflow.model.VehicleCategory.ECONOMY, 0));
        expectMoney("Capped by maxMultiplier", 1.50,
                new SurgePricing(new StandardPricing(), 1.50).multiplierFor(0));
    }

    private static void testPaymentMethods() {
        section("3. Cash, card and wallet payments");
        PaymentResult cash = new CashPayment().charge(12.40);
        expect("Cash always succeeds", cash.success());
        expect("Cash message describes the collection", cash.message().contains("12.40"));

        CardPayment card = new CardPayment("4242424242424242", 50.00);
        expect("Valid card number passes Luhn", CardPayment.luhnValid("4242424242424242"));
        expect("Broken card number fails Luhn", !CardPayment.luhnValid("4242424242424241"));
        expect("Card charge within limit succeeds", card.charge(30.00).success());
        expectMoney("Card credit reduced after success", 20.00, card.getAvailableCredit());
        PaymentResult declined = card.charge(30.00);
        expect("Card charge above credit is declined", !declined.success());
        expect("Declined message explains the limit", declined.message().contains("declined"));
        expectMoney("Declined charge leaves credit untouched", 20.00, card.getAvailableCredit());
        card.repay(20.00);
        expect("Card works again after repayment", card.charge(25.00).success());
        expectThrows("Invalid card number is rejected at construction",
                () -> new CardPayment("1234", 10.00));

        WalletPayment wallet = new WalletPayment("w-1", 10.00);
        PaymentResult poor = wallet.charge(12.00);
        expect("Wallet charge above balance fails", !poor.success());
        expect("Wallet failure mentions the balance", poor.message().contains("balance"));
        wallet.topUp(5.00);
        expect("Wallet charge succeeds after top-up", wallet.charge(12.00).success());
        expectMoney("Wallet balance is exact", 3.00, wallet.getBalance());
        expectThrows("Zero charge is a caller error", () -> wallet.charge(0.0));
    }

    private static void testPaymentBookKeeping() {
        section("4. Payment records, revenue and driver earnings");
        PaymentService payments = newPaymentService();
        Driver driver = demoDriver("D1");
        PaymentMethod cash = new CashPayment();

        PaymentResult first = payments.settleCharge("R1", driver, 20.00, cash, 10);
        expect("First charge succeeds", first.success());
        expectMoney("Gross charged counts the fare", 20.00, payments.getGrossCharged());
        expectMoney("Platform keeps 20%", 4.00, payments.getPlatformRevenue());
        expectMoney("Driver is credited 80%", 16.00, payments.getDriverEarningsTotal());
        expectMoney("Driver earnings are stored on the Driver", 16.00, driver.getEarnings());
        expectInt("One transaction recorded", 1, payments.getTransactions().size());

        payments.settleCharge("R1", driver, 20.00, cash, 11);
        expectInt("Duplicate charge records no second transaction", 1, payments.getTransactions().size());
        expectMoney("Duplicate charge does not double credit", 16.00, driver.getEarnings());

        CardPayment tinyCard = new CardPayment("4242424242424242", 5.00);
        PaymentResult failed = payments.settleCharge("R2", driver, 12.00, tinyCard, 12);
        expect("Charge above card limit fails", !failed.success());
        expectMoney("Failed charge adds no revenue", 20.00, payments.getGrossCharged());
        expectMoney("Failed charge adds no driver pay", 16.00, driver.getEarnings());
        expectInt("Failure is still recorded as an attempt", 2, payments.getTransactions().size());
        expectInt("Failure counter increments", 1, payments.getFailedAttempts());
        expect("Failed ride is not marked paid", !payments.hasSettledPayment("R2"));

        tinyCard.repay(20.00);
        PaymentResult retried = payments.retrySettlement("R2", driver, 12.00, tinyCard, 13);
        expect("Retry after top-up succeeds", retried.success());
        expectMoney("Retry adds the fare once", 32.00, payments.getGrossCharged());
        expectInt("Retry appends a third transaction", 3, payments.getTransactions().size());

        Transaction failedRecord = payments.getTransactions("R2").get(0);
        expect("Failed record keeps zero money", !failedRecord.success()
                && failedRecord.platformFee() == 0.0 && failedRecord.driverEarnings() == 0.0);
        expectThrows("A failed record cannot claim revenue",
                () -> new Transaction("R9", "D1", 5.00, "Cash", Transaction.Kind.RIDE_FARE,
                        false, "nope", 1, 1.00, 0.0));
    }

    private static void testCancellationFee() {
        section("5. Cancellation charges");
        PaymentService payments = newPaymentService();
        Driver driver = demoDriver("D2");
        expectMoney("25% of a 12.00 fare is the fee", 2.00, payments.cancellationFee(12.00));
        expectMoney("Fee is clamped at the minimum", 1.00, payments.cancellationFee(1.00));
        expectMoney("Fee never exceeds the cap", 2.00, payments.cancellationFee(40.00));

        PaymentResult fee = payments.settleCancellation("R3", driver.getId(), 2.00, new CashPayment(), 20);
        expect("Cancellation fee is charged", fee.success());
        expectMoney("Fee becomes platform revenue", 2.00, payments.getPlatformRevenue());
        expectMoney("No driver pay for a cancelled trip", 0.00, driver.getEarnings());
        payments.settleCancellation("R3", driver.getId(), 2.00, new CashPayment(), 21);
        expectInt("Same cancellation is never billed twice", 1, payments.getTransactions().size());
    }

    private static void testAnalytics() {
        section("6. Operational report");
        PaymentService payments = newPaymentService();
        Driver d1 = demoDriver("D1");
        Driver d2 = demoDriver("D2");
        payments.settleCharge("R1", d1, 20.00, new CashPayment(), 10);
        payments.settleCancellation("R2", d2.getId(), 2.00, new CashPayment(), 12);

        AnalyticsService analytics = new AnalyticsService(payments);
        // D1 worked a 15 minute assignment, so utilisation must be 15/30 = 50%.
        d1.assign("R1", 0);
        d1.release("R1", 15, true);
        AnalyticsService.Report report = analytics.snapshot(java.util.List.of(),
                java.util.List.of(d1, d2), payments.getTransactions(), 30);
        String text = AnalyticsService.render(report);
        expect("Report names the observation minute", text.contains("t = 30 min"));
        expect("Report shows payment totals", text.contains("2 successful"));
        expect("Report shows platform revenue", text.contains("6.00"));
        expect("Report lists driver utilisation", text.contains("Driver utilisation"));
        expectMoney("Utilisation uses the driver's busy minutes", 50.0,
                report.utilisation().get(d1.getId()));
        expectMoney("Idle driver shows zero utilisation", 0.0, report.utilisation().get(d2.getId()));
        System.out.print(indent(text));
    }

    private static void testStrategyComparison() {
        section("7. Dispatch strategy comparison");
        AnalyticsService.Report nearest = new AnalyticsService.Report(40, 10, 8, 1, 1, 0,
                8, 3.20, 8, 12.50, 8, 96.40, 8, 0, 96.40, 19.28, 77.12, 0.00,
                Map.of("ECONOMY", 6, "XL", 2), Map.of("D1", 5, "D2", 3), Map.of("D1", 62.5, "D2", 48.0));
        AnalyticsService.Report balanced = new AnalyticsService.Report(40, 10, 9, 0, 1, 0,
                9, 2.10, 9, 11.80, 9, 104.10, 9, 0, 104.10, 20.82, 83.28, 0.00,
                Map.of("ECONOMY", 7, "XL", 2), Map.of("D1", 5, "D2", 4), Map.of("D1", 55.0, "D2", 60.0));

        Map<String, AnalyticsService.Report> reports = new LinkedHashMap<>();
        reports.put("Nearest", nearest);
        reports.put("Balanced", balanced);
        String table = AnalyticsService.compare(reports);
        expect("Comparison lists both strategies", table.contains("Nearest") && table.contains("Balanced"));
        expect("Comparison shows average wait", table.contains("Avg passenger wait"));
        System.out.print(indent(table));
    }

    // ------------------------------------------------------------------ helpers

    private static Driver demoDriver(String id) {
        Driver driver = new Driver(id, "Driver " + id, new EconomyVehicle("PLATE-" + id), new Location(0, 0));
        driver.setOnline(true, 0);
        return driver;
    }

    private static void section(String title) {
        System.out.printf("%n[%s]%n", title);
    }

    private static void expect(String label, boolean condition) {
        checks++;
        if (!condition) failures++;
        System.out.printf("  %s %s%n", condition ? "PASS" : "FAIL", label);
    }

    private static void expectMoney(String label, double expected, double actual) {
        boolean ok = Math.abs(expected - actual) < 0.001;
        checks++;
        if (!ok) failures++;
        System.out.printf("  %s %s (expected %.2f, got %.2f)%n", ok ? "PASS" : "FAIL", label, expected, actual);
    }

    private static void expectInt(String label, int expected, int actual) {
        boolean ok = expected == actual;
        checks++;
        if (!ok) failures++;
        System.out.printf("  %s %s (expected %d, got %d)%n", ok ? "PASS" : "FAIL", label, expected, actual);
    }

    private static void expectThrows(String label, Runnable action) {
        checks++;
        try {
            action.run();
            failures++;
            System.out.printf("  FAIL %s (no exception thrown)%n", label);
        } catch (RuntimeException expected) {
            System.out.printf("  PASS %s (%s)%n", label, expected.getClass().getSimpleName());
        }
    }

    private static String indent(String text) {
        StringBuilder out = new StringBuilder();
        for (String line : text.split("\\R")) out.append("    ").append(line).append(System.lineSeparator());
        return out.toString();
    }
}

