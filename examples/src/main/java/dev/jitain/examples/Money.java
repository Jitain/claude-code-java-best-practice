package dev.jitain.examples;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Currency;
import java.util.Objects;

/**
 * Money as a validated value object: {@link BigDecimal} (never
 * {@code double}), an explicit currency, and rounding decided in one place.
 * Invalid states are rejected in the compact constructor, so a
 * {@code Money} instance is always safe to use.
 */
public record Money(BigDecimal amount, Currency currency) {

    public Money {
        Objects.requireNonNull(amount, "amount");
        Objects.requireNonNull(currency, "currency");
        amount = amount.setScale(currency.getDefaultFractionDigits(), RoundingMode.HALF_EVEN);
    }

    public static Money of(String amount, String currencyCode) {
        return new Money(new BigDecimal(amount), Currency.getInstance(currencyCode));
    }

    public Money add(Money other) {
        requireSameCurrency(other);
        return new Money(amount.add(other.amount), currency);
    }

    public Money subtract(Money other) {
        requireSameCurrency(other);
        return new Money(amount.subtract(other.amount), currency);
    }

    private void requireSameCurrency(Money other) {
        Objects.requireNonNull(other, "other");
        if (!currency.equals(other.currency)) {
            throw new IllegalArgumentException(
                    "currency mismatch: " + currency + " vs " + other.currency);
        }
    }

    public static void main(String[] args) {
        Money price = Money.of("19.99", "GBP");
        Money tax = Money.of("4.00", "GBP");
        Money total = price.add(tax);
        if (!total.equals(Money.of("23.99", "GBP"))) {
            throw new AssertionError("expected 23.99 GBP, got " + total);
        }

        // Scale is normalised to the currency's fraction digits.
        if (!Money.of("10", "GBP").amount().equals(new BigDecimal("10.00"))) {
            throw new AssertionError("expected scale 2 for GBP");
        }

        boolean rejected = false;
        try {
            price.add(Money.of("1.00", "USD"));
        } catch (IllegalArgumentException expected) {
            rejected = true;
        }
        if (!rejected) {
            throw new AssertionError("mixing currencies should be rejected");
        }
        System.out.println("Money: all checks passed");
    }
}
