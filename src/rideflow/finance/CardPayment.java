package rideflow.finance;

import java.util.Locale;
import java.util.Objects;

/**
 * MEMBER 4 — simulated credit/debit card payment.
 *
 * <p>A card carries a spending limit. A charge above the remaining limit is
 * <em>declined</em>: the method returns a failed {@link PaymentResult} and
 * nothing is deducted, which is exactly the "payment failure" scenario in the
 * proposal (the failed attempt is recorded but never counted as revenue).</p>
 *
 * <p>Card numbers are validated with the Luhn checksum so the demo cannot be
 * driven with nonsense input. {@code 4242424242424242} is a valid test number.
 * Only the last four digits are ever stored for display, mirroring how a real
 * terminal prints a receipt.</p>
 *
 * <p>Card details persist across charges on purpose: two rides paid by the same
 * card share one remaining limit, so the second charge can fail after the first
 * succeeded.</p>
 */
public final class CardPayment implements PaymentMethod {

    private final String last4;
    private final String brand;
    private double availableCredit;
    private int successfulCharges;

    public CardPayment(String cardNumber, double creditLimit) {
        String digits = requireValidNumber(cardNumber);
        if (!Double.isFinite(creditLimit) || creditLimit < 0)
            throw new IllegalArgumentException("Credit limit must be finite and nonnegative");
        this.last4 = digits.substring(digits.length() - 4);
        this.brand = brandOf(digits);
        this.availableCredit = PricingService.roundCurrency(creditLimit);
    }

    /** Default demo card with a 50.00 limit. */
    public static CardPayment demoCard() { return new CardPayment("4242424242424242", 50.00); }

    public String getLast4() { return last4; }

    public String getBrand() { return brand; }

    public double getAvailableCredit() { return availableCredit; }

    public int getSuccessfulCharges() { return successfulCharges; }

    /** Simulates the card holder paying part of the outstanding balance. */
    public void repay(double amount) {
        if (!Double.isFinite(amount) || amount < 0)
            throw new IllegalArgumentException("Repayment must be finite and nonnegative");
        availableCredit = PricingService.roundCurrency(availableCredit + amount);
    }

    @Override
    public PaymentResult charge(double amount) {
        PaymentChecks.requireChargeable(amount);
        double rounded = PricingService.roundCurrency(amount);
        if (rounded > availableCredit) {
            return PaymentResult.failed(String.format(Locale.ROOT,
                    "Card %s declined: %.2f requested but only %.2f credit available",
                    mask(), rounded, availableCredit));
        }
        availableCredit = PricingService.roundCurrency(availableCredit - rounded);
        successfulCharges++;
        return PaymentResult.ok(String.format(Locale.ROOT,
                "Card %s charged %.2f", mask(), rounded));
    }

    @Override
    public String label() { return "Card (" + mask() + ")"; }

    private String mask() { return brand + " **** " + last4; }

    private static String brandOf(String digits) {
        if (digits.startsWith("4")) return "Visa";
        if (digits.startsWith("5")) return "Mastercard";
        if (digits.startsWith("34") || digits.startsWith("37")) return "Amex";
        return "Card";
    }

    /** Returns the digits, rejecting anything that is not a Luhn-valid 16-digit number. */
    private static String requireValidNumber(String cardNumber) {
        Objects.requireNonNull(cardNumber, "Card number");
        String digits = cardNumber.replaceAll("[ -]", "");
        if (!digits.matches("\\d{16}"))
            throw new IllegalArgumentException("Card number must contain exactly 16 digits");
        if (!luhnValid(digits))
            throw new IllegalArgumentException("Card number failed the Luhn checksum");
        return digits;
    }

    /** Standard Luhn (mod 10) checksum; public so self-tests can check the rule. */
    public static boolean luhnValid(String digits) {
        if (digits == null || !digits.matches("\\d{16}")) return false;
        int sum = 0;
        boolean doubleIt = false;
        for (int i = digits.length() - 1; i >= 0; i--) {
            int value = digits.charAt(i) - '0';
            if (doubleIt) {
                value *= 2;
                if (value > 9) value -= 9;
            }
            sum += value;
            doubleIt = !doubleIt;
        }
        return sum % 10 == 0;
    }
}
