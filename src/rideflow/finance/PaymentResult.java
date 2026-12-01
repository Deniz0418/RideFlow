package rideflow.finance;

/**
 * Outcome of one simulated charge attempt.
 *
 * The record is intentionally tiny: only success and a human-readable
 * message. Amounts belong to Transaction, because a failed
 * attempt is a record but never revenue. Use ok(String) and
 * failed(String) so callers cannot invert the two states by accident.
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
