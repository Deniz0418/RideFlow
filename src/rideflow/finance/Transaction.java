package rideflow.finance;

/**
 * MEMBER 4 — one immutable financial record (a successful or failed attempt).
 *
 * <p>A transaction is the audit trail of the finance package. It always exists,
 * even for a failed charge, but only a successful transaction contributes to
 * revenue and earnings. That split is what prevents "failed payment counted as
 * income" bugs.</p>
 *
 * <p>The record also stores the split applied to a successful charge:</p>
 * <ul>
 *   <li>{@code platformFee} — the platform commission retained from the fare</li>
 *   <li>{@code driverEarnings} — the remainder credited to the driver</li>
 * </ul>
 * <p>For a cancellation fee the whole amount is platform revenue and
 * {@code driverEarnings} is zero. For any failed attempt both are zero.</p>
 *
 * @param rideId          ride this record belongs to
 * @param driverId        driver paid by the ride, or {@code "-"} when unknown
 * @param amount          amount the charge attempted (always positive)
 * @param paymentMethod   label of the payment method used, for example "Cash"
 * @param kind            ride fare or cancellation fee
 * @param success         whether the charge succeeded
 * @param message         outcome message from the payment method
 * @param minute          simulated minute of the attempt
 * @param platformFee     commission credited to the platform (0 on failure)
 * @param driverEarnings  earnings credited to the driver (0 on failure)
 */
public record Transaction(
        String rideId,
        String driverId,
        double amount,
        String paymentMethod,
        Kind kind,
        boolean success,
        String message,
        int minute,
        double platformFee,
        double driverEarnings) {

    /** Why money was moved. */
    public enum Kind { RIDE_FARE, CANCELLATION_FEE }

    public Transaction {
        rideId = requireText(rideId, "Ride ID");
        driverId = requireText(driverId, "Driver ID");
        paymentMethod = requireText(paymentMethod, "Payment method");
        message = requireText(message, "Message");
        if (kind == null)
            throw new IllegalArgumentException("Transaction kind must not be null");
        requireMoney(amount, "Amount", false);
        requireMoney(platformFee, "Platform fee", true);
        requireMoney(driverEarnings, "Driver earnings", true);
        if (minute < 0)
            throw new IllegalArgumentException("Minute must not be negative");
        if (!success && (platformFee != 0.0 || driverEarnings != 0.0))
            throw new IllegalArgumentException("A failed transaction cannot move money");
    }

    /** Net effect on the platform's own revenue, which excludes driver pay. */
    public double netPlatformRevenue() { return success ? platformFee : 0.0; }

    /** Net effect on driver earnings, which excludes platform commission. */
    public double netDriverEarnings() { return success ? driverEarnings : 0.0; }

    private static String requireText(String value, String name) {
        if (value == null || value.isBlank())
            throw new IllegalArgumentException(name + " must not be blank");
        return value.strip();
    }

    private static void requireMoney(double value, String name, boolean allowZero) {
        if (!Double.isFinite(value) || value < 0 || (!allowZero && value == 0))
            throw new IllegalArgumentException(name + " must be finite and "
                    + (allowZero ? "nonnegative" : "greater than zero"));
    }
}
