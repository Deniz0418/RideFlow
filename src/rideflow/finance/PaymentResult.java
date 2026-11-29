package rideflow.finance;

/**
 * MEMBER 4 — outcome of one simulated charge attempt.
 *
 * <p>The record is intentionally tiny: only {@code success} and a human-readable
 * {@code message}. Amounts belong to {@link Transaction}, because a failed
 * attempt is a record but never revenue. Use {@link #ok(String)} and
 * {@link #failed(String)} so callers cannot invert the two states by accident.</p>
 */
public record PaymentResult(boolean success, String message) {

    public PaymentResult {
        if (message == null)
            throw new IllegalArgumentException("Payment message must not be null");
        message = message.strip();
        if (message.isEmpty())
            throw new IllegalArgumentException("Payment message must not be blank");
    }

    public static PaymentResult ok(String message) { return new PaymentResult(true, message); }

    public static PaymentResult failed(String message) { return new PaymentResult(false, message); }

    @Override
    public String toString() {
        return (success ? "SUCCESS" : "FAILED") + ": " + message;
    }
}
