package rideflow.finance;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import rideflow.booking.Ride;
import rideflow.booking.RideStatus;
import rideflow.model.Driver;

/**
 * MEMBER 4 — charges completed rides, keeps the financial records and owns the
 * revenue / driver-earnings totals.
 *
 * <h2>What this service guarantees</h2>
 * <ul>
 *   <li><b>Completed rides only.</b> {@link #processPayment} refuses a ride that
 *       Booking has not marked {@link RideStatus#COMPLETED}; finance never
 *       changes ride status or driver availability.</li>
 *   <li><b>One financial outcome per ride.</b> Results are keyed by ride ID. A
 *       second call for the same ride returns the recorded outcome and charges
 *       nothing, so engine retries and duplicate menu actions cannot double
 *       charge a passenger or double credit a driver.</li>
 *   <li><b>Truthful revenue.</b> Only a successful charge moves money. A declined
 *       charge is recorded as a failed {@link Transaction} with zero revenue and
 *       zero earnings.</li>
 *   <li><b>Earnings credited once.</b> On success the fare is split into platform
 *       commission and driver pay, and {@link Driver#addEarnings(double)} is
 *       called exactly once for that transaction.</li>
 *   <li><b>Exceptions mean "unknown".</b> If a payment method throws, the service
 *       records nothing and rethrows, so the simulation engine keeps the ride in
 *       its retry list and a later attempt can still settle it.</li>
 * </ul>
 *
 * <p>A failed trip payment can be retried deliberately with
 * {@link #retryPayment}. Completed workload and paid earnings stay separate
 * measures: the driver's completed-ride counter belongs to Member 1, the money
 * belongs to Finance.</p>
 */
public final class PaymentService {

    /** Share of each fare retained by the platform; the rest becomes driver pay. */
    public static final double DEFAULT_COMMISSION_RATE = 0.20;

    /** Cancellation fee bounds, applied after assignment and before pickup. */
    public static final double CANCELLATION_FEE_RATE = 0.25;
    public static final double MIN_CANCELLATION_FEE = 1.00;
    public static final double MAX_CANCELLATION_FEE = 2.00;

    private final double commissionRate;
    private final Map<String, PaymentResult> results = new LinkedHashMap<>();
    private final List<Transaction> transactions = new ArrayList<>();
    private final Map<String, Integer> methodUsage = new LinkedHashMap<>();

    private double grossCharged;
    private double platformRevenue;
    private double driverEarningsTotal;
    private int successfulPayments;
    private int failedPayments;

    public PaymentService() { this(DEFAULT_COMMISSION_RATE); }

    public PaymentService(double commissionRate) {
        if (!Double.isFinite(commissionRate) || commissionRate < 0 || commissionRate > 1)
            throw new IllegalArgumentException("Commission rate must be between 0 and 1");
        this.commissionRate = commissionRate;
    }

    public double getCommissionRate() { return commissionRate; }

    /**
     * Charges the confirmed fare of a completed ride.
     *
     * @param ride   ride that Booking has completed
     * @param method payment method selected for the ride
     * @param minute simulated minute of the attempt
     * @return the recorded outcome (cached when this ride already has one)
     * @throws IllegalStateException if the ride is not completed or has no driver
     */
    public PaymentResult processPayment(Ride ride, PaymentMethod method, int minute) {
        Objects.requireNonNull(ride, "Ride");
        Objects.requireNonNull(method, "Payment method");
        if (ride.getStatus() != RideStatus.COMPLETED)
            throw new IllegalStateException("Payment is only allowed for a completed ride: " + ride.getId());
        Driver driver = ride.getDriver();
        if (driver == null)
            throw new IllegalStateException("A completed ride must have a driver: " + ride.getId());
        return settleChargeInternal(ride.getId(), driver, ride.getQuotedFare(), method, minute, false);
    }

    /**
     * Re-attempts a ride whose recorded payment failed, for example after the
     * passenger topped up the wallet. A ride that already succeeded is never
     * charged again.
     */
    public PaymentResult retryPayment(Ride ride, PaymentMethod method, int minute) {
        Objects.requireNonNull(ride, "Ride");
        Objects.requireNonNull(method, "Payment method");
        if (ride.getStatus() != RideStatus.COMPLETED)
            throw new IllegalStateException("Payment is only allowed for a completed ride: " + ride.getId());
        Driver driver = ride.getDriver();
        if (driver == null)
            throw new IllegalStateException("A completed ride must have a driver: " + ride.getId());
        return retrySettlement(ride.getId(), driver, ride.getQuotedFare(), method, minute);
    }

    /**
     * Re-attempts a ride that previously failed, at the lower (ID based) level.
     * The retry appends a second transaction, and a successful ride is never
     * charged twice.
     */
    public PaymentResult retrySettlement(String rideId, Driver driver, double amount,
            PaymentMethod method, int minute) {
        return settleChargeInternal(rideId, driver, amount, method, minute, true);
    }

    /**
     * Lower-level entry point used by {@link #processPayment} and by the module's
     * self-test: charges a completed ride identified by its ID and driver.
     *
     * @param rideId ride the fare belongs to; acts as the deduplication key
     * @param driver driver credited on success
     * @param amount confirmed fare, positive
     * @param method payment method to attempt
     * @param minute simulated minute of the attempt
     */
    public PaymentResult settleCharge(String rideId, Driver driver, double amount,
            PaymentMethod method, int minute) {
        return settleChargeInternal(rideId, driver, amount, method, minute, false);
    }

    /**
     * Charges the cancellation fee for a ride cancelled after a driver was
     * assigned but before pickup. The fee is platform revenue; no driver pay is
     * credited because the trip never started.
     *
     * @return the recorded outcome, or a failed result when no fee is due
     */
    public PaymentResult chargeCancellationFee(Ride ride, PaymentMethod method, int minute) {
        Objects.requireNonNull(ride, "Ride");
        Objects.requireNonNull(method, "Payment method");
        if (ride.getStatus() != RideStatus.CANCELLED)
            throw new IllegalStateException("Cancellation fees need a cancelled ride: " + ride.getId());
        if (ride.getAssignedAt() < 0 || ride.getPickupAt() >= 0)
            return PaymentResult.failed("No cancellation fee is due: the trip had not been assigned "
                    + "or the passenger had already been picked up");
        Driver driver = ride.getDriver();
        double fee = cancellationFee(ride.getQuotedFare());
        return settleCancellation(ride.getId(), driver == null ? "-" : driver.getId(), fee, method, minute);
    }

    /**
     * Fee rule used by {@link #chargeCancellationFee}: a quarter of the quoted
     * fare, clamped to [1.00, 2.00] and rounded to cents.
     */
    public double cancellationFee(double quotedFare) {
        if (!Double.isFinite(quotedFare) || quotedFare < 0)
            throw new IllegalArgumentException("Quoted fare must be finite and nonnegative");
        double fee = quotedFare * CANCELLATION_FEE_RATE;
        fee = Math.max(MIN_CANCELLATION_FEE, Math.min(MAX_CANCELLATION_FEE, fee));
        return PricingService.roundCurrency(fee);
    }

    /** Lower-level cancellation entry point used by self-tests and the console. */
    public PaymentResult settleCancellation(String rideId, String driverId, double fee,
            PaymentMethod method, int minute) {
        return settleCancellationInternal(rideId, driverId, fee, method, minute, false);
    }

    /** Retries a previously declined/exceptional cancellation-fee attempt without double charging success. */
    public PaymentResult retryCancellationFee(Ride ride, PaymentMethod method, int minute) {
        Objects.requireNonNull(ride, "Ride");
        Objects.requireNonNull(method, "Payment method");
        if (ride.getStatus() != RideStatus.CANCELLED)
            throw new IllegalStateException("Cancellation fees need a cancelled ride: " + ride.getId());
        if (ride.getAssignedAt() < 0 || ride.getPickupAt() >= 0)
            throw new IllegalStateException("No cancellation fee is due for ride: " + ride.getId());
        Driver driver = ride.getDriver();
        double fee = cancellationFee(ride.getQuotedFare());
        return settleCancellationInternal(ride.getId(), driver == null ? "-" : driver.getId(),
                fee, method, minute, true);
    }

    private PaymentResult settleCancellationInternal(String rideId, String driverId, double fee,
            PaymentMethod method, int minute, boolean allowRetryAfterFailure) {
        Objects.requireNonNull(rideId, "Ride ID");
        Objects.requireNonNull(driverId, "Driver ID");
        Objects.requireNonNull(method, "Payment method");
        PaymentChecks.requireChargeable(fee);
        if (minute < 0)
            throw new IllegalArgumentException("Minute must not be negative");
        String key = cancellationKey(rideId);
        PaymentResult previous = results.get(key);
        if (previous != null && (previous.success() || !allowRetryAfterFailure)) return previous;
        return record(key, rideId, driverId, fee, method, minute,
                Transaction.Kind.CANCELLATION_FEE, null);
    }

    /** Recorded fare outcome per ride ID, unmodifiable snapshot. */
    public Map<String, PaymentResult> getResults() {
        Map<String, PaymentResult> snapshot = new LinkedHashMap<>();
        results.forEach((key, value) -> { if (!key.startsWith("cancel:")) snapshot.put(key, value); });
        return Map.copyOf(snapshot);
    }

    /** All attempts in recording order, unmodifiable snapshot. */
    public List<Transaction> getTransactions() { return List.copyOf(transactions); }

    /** Attempts belonging to one ride, in recording order. */
    public List<Transaction> getTransactions(String rideId) {
        Objects.requireNonNull(rideId, "Ride ID");
        List<Transaction> matches = new ArrayList<>();
        for (Transaction transaction : transactions)
            if (transaction.rideId().equals(rideId)) matches.add(transaction);
        return List.copyOf(matches);
    }

    public boolean hasSettledPayment(String rideId) {
        PaymentResult result = results.get(rideId);
        return result != null && result.success();
    }

    /** Sum of successful charges, including cancellation fees. */
    public double getGrossCharged() { return PricingService.roundCurrency(grossCharged); }

    /** Platform commission plus cancellation fees (never driver pay). */
    public double getPlatformRevenue() { return PricingService.roundCurrency(platformRevenue); }

    /** Total credited to drivers through {@link Driver#addEarnings(double)}. */
    public double getDriverEarningsTotal() { return PricingService.roundCurrency(driverEarningsTotal); }

    public int getSuccessfulPayments() { return successfulPayments; }

    public int getFailedAttempts() { return failedPayments; }

    /** Successful charges per payment-method label, for reports and comparisons. */
    public Map<String, Integer> getMethodUsage() { return Map.copyOf(methodUsage); }

    // ------------------------------------------------------------------ internals

    private PaymentResult settleChargeInternal(String rideId, Driver driver, double amount,
            PaymentMethod method, int minute, boolean allowRetryAfterFailure) {
        Objects.requireNonNull(rideId, "Ride ID");
        Objects.requireNonNull(driver, "Driver");
        Objects.requireNonNull(method, "Payment method");
        PaymentChecks.requireChargeable(amount);
        if (minute < 0)
            throw new IllegalArgumentException("Minute must not be negative");
        PaymentResult previous = results.get(rideId);
        if (previous != null && (previous.success() || !allowRetryAfterFailure))
            return previous;
        return record(rideId, rideId, driver.getId(), amount, method, minute,
                Transaction.Kind.RIDE_FARE, driver);
    }

    private PaymentResult record(String key, String rideId, String driverId, double amount,
            PaymentMethod method, int minute, Transaction.Kind kind, Driver driverToCredit) {
        double rounded = PricingService.roundCurrency(amount);
        if (rounded <= 0)
            throw new IllegalArgumentException("Charge amount must be greater than zero");

        PaymentResult result = method.charge(rounded); // exceptions propagate: nothing is recorded
        if (result == null)
            throw new IllegalStateException("Payment method returned no result");

        double platformFee = 0;
        double driverEarnings = 0;
        if (result.success()) {
            if (kind == Transaction.Kind.CANCELLATION_FEE) {
                // The whole cancellation fee is platform revenue: no trip was served.
                platformFee = rounded;
            } else {
                platformFee = PricingService.roundCurrency(rounded * commissionRate);
                driverEarnings = driverToCredit == null
                        ? 0.0
                        : PricingService.roundCurrency(rounded - platformFee);
            }
            grossCharged += rounded;
            platformRevenue += platformFee;
            driverEarningsTotal += driverEarnings;
            successfulPayments++;
            if (driverToCredit != null && driverEarnings > 0)
                driverToCredit.addEarnings(driverEarnings);
            methodUsage.merge(method.label(), 1, Integer::sum);
        } else {
            failedPayments++;
        }

        Transaction transaction = new Transaction(rideId, driverId, rounded, method.label(), kind,
                result.success(), result.message(), minute, platformFee, driverEarnings);
        transactions.add(transaction);
        results.put(key, result);
        return result;
    }

    private static String cancellationKey(String rideId) {
        return "cancel:" + rideId;
    }
}
