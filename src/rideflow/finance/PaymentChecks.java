package rideflow.finance;

/**
 * MEMBER 4 — shared validation for simulated payment methods.
 *
 * <p>Kept package-private on purpose: it is an implementation detail of the
 * finance package, not part of the UML contract.</p>
 */
final class PaymentChecks {

    private PaymentChecks() { }

    /** Rejects amounts that no payment method could ever charge. */
    static void requireChargeable(double amount) {
        if (!Double.isFinite(amount))
            throw new IllegalArgumentException("Amount must be finite");
        if (amount <= 0)
            throw new IllegalArgumentException("Amount must be greater than zero");
    }
}
