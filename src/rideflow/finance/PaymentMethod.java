package rideflow.finance;

/**
 * MEMBER 4 — simulated payment method (Strategy pattern).
 *
 * <p>Cash, card and wallet each implement this interface. {@link PaymentService}
 * depends only on the interface, so a new payment type can be added without
 * touching the service, the ride lifecycle or the simulation engine.</p>
 *
 * <p>Implementations must be truthful: they return a failed
 * {@link PaymentResult} for a declined charge and they never pretend money moved.
 * A caller error (negative amount, invalid card number) is an
 * {@link IllegalArgumentException}; a business refusal (insufficient funds) is a
 * failed result, which is recorded as an attempt but never as revenue.</p>
 */
@FunctionalInterface
public interface PaymentMethod {

    /**
     * Attempts to charge {@code amount}.
     *
     * @param amount charge amount in currency units, finite and greater than zero
     * @return the truthful outcome of this simulated charge
     */
    PaymentResult charge(double amount);

    /** Display name used in transactions and reports, for example "Card (**** 4242)". */
    default String label() {
        return getClass().getSimpleName();
    }
}
