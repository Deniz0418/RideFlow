package rideflow.finance;

import java.util.Locale;
import java.util.Objects;

/**
 * MEMBER 4 — simulated digital wallet payment.
 *
 * <p>The wallet holds a prepaid balance. A charge larger than the balance is a
 * failed attempt ("insufficient funds") and leaves the balance untouched. A
 * successful charge deducts exactly the charged amount, so repeated rides
 * deplete one shared wallet — the natural way to demonstrate failure and
 * recovery (top up, retry) in the console demo.</p>
 */
public final class WalletPayment implements PaymentMethod {

    private final String walletId;
    private double balance;

    public WalletPayment(String walletId, double balance) {
        Objects.requireNonNull(walletId, "Wallet ID");
        if (walletId.isBlank())
            throw new IllegalArgumentException("Wallet ID must not be blank");
        if (!Double.isFinite(balance) || balance < 0)
            throw new IllegalArgumentException("Wallet balance must be finite and nonnegative");
        this.walletId = walletId.strip();
        this.balance = PricingService.roundCurrency(balance);
    }

    public static WalletPayment demoWallet() { return new WalletPayment("wallet-demo", 100.00); }

    public String getWalletId() { return walletId; }

    public double getBalance() { return balance; }

    public void topUp(double amount) {
        if (!Double.isFinite(amount) || amount <= 0)
            throw new IllegalArgumentException("Top-up amount must be finite and greater than zero");
        balance = PricingService.roundCurrency(balance + amount);
    }

    @Override
    public PaymentResult charge(double amount) {
        PaymentChecks.requireChargeable(amount);
        double rounded = PricingService.roundCurrency(amount);
        if (rounded > balance) {
            return PaymentResult.failed(String.format(Locale.ROOT,
                    "Wallet %s declined: %.2f requested but balance is %.2f",
                    walletId, rounded, balance));
        }
        balance = PricingService.roundCurrency(balance - rounded);
        return PaymentResult.ok(String.format(Locale.ROOT,
                "Wallet %s charged %.2f, remaining balance %.2f", walletId, rounded, balance));
    }

    @Override
    public String label() { return "Wallet (" + walletId + ")"; }
}
