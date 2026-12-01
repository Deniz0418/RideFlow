package rideflow.finance;

/**
 * Simulated payment method (Strategy pattern).
 *
 * Cash, card and wallet each implement this interface. PaymentService
 * depends only on the interface, so a new payment type can be added without
 * touching the service, the ride lifecycle or the simulation engine.
 *
 * Implementations must be truthful: they return a failed
 * PaymentResult for a declined charge and they never pretend money moved.
 * A caller error (negative amount, invalid card number) is an
 * IllegalArgumentException; a business refusal (insufficient funds) is a
 * failed result, which is recorded as an attempt but never as revenue.
 */
@FunctionalInterface
public interface PaymentMethod {

    /**
     * Attempts to charge amount.
     *
     * @param amount charge amount in currency units, finite and greater than zero
     * @return the truthful outcome of this simulated charge
     */
    PaymentResult charge(double amount);

    /**
     * Display name used in transactions and reports, for example "Card (**** 4242)".
     */
    default String label() {
        return getClass().getSimpleName();
    }
}
