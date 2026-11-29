package rideflow.finance;

import java.util.Locale;
import java.util.Objects;

/**
 * MEMBER 4 — simulated cash payment.
 *
 * <p>Cash cannot be declined by a bank, so it always succeeds once the driver
 * hands over the change. The only failure mode is caller error, which is
 * reported as an {@link IllegalArgumentException} rather than as a failed
 * transaction.</p>
 */
public final class CashPayment implements PaymentMethod {

    private final String currency;

    public CashPayment() { this("SGD"); }

    public CashPayment(String currency) {
        Objects.requireNonNull(currency, "Currency");
        if (currency.isBlank())
            throw new IllegalArgumentException("Currency must not be blank");
        this.currency = currency.strip();
    }

    public String getCurrency() { return currency; }

    @Override
    public PaymentResult charge(double amount) {
        PaymentChecks.requireChargeable(amount);
        return PaymentResult.ok(String.format(Locale.ROOT,
                "Cash %s %.2f collected by the driver", currency, amount));
    }

    @Override
    public String label() { return "Cash"; }
}
