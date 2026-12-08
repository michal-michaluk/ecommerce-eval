package shop.shopping.money;

import java.util.Currency;
import java.util.Locale;
import java.util.Objects;

import shop.shopping.error.ShoppingException;

public record Money(long amount, String currency, Kind kind) {

    public enum Kind {
        charge,
        discount
    }

    private static final Locale POLISH = Locale.forLanguageTag("pl-PL");

    private static final String MINUS = "\u2212";

    public Money {
        kind = kind == null ? Kind.charge : kind;
        if (amount < 0) {
            throw new ShoppingException(ShoppingException.Error.AMOUNT_NEGATIVE, amount);
        }
        decimals(currency);
    }

    public Money(long amount, String currency) {
        this(amount, currency, Kind.charge);
    }

    public static Money zero(String currency) {
        return new Money(0, currency, Kind.charge);
    }

    public static Money zero(String currency, Kind kind) {
        return new Money(0, currency, kind);
    }

    public static long fineUnitsPer(String currency) {
        return pow10(decimals(currency) + 1);
    }

    public Money times(int quantity) {
        if (quantity < 1) {
            throw new ShoppingException(ShoppingException.Error.QUANTITY_NOT_POSITIVE, quantity);
        }
        try {
            return new Money(Math.multiplyExact(amount, quantity), currency, kind);
        } catch (ArithmeticException beyondTheFineUnit) {
            throw new ShoppingException(ShoppingException.Error.AMOUNT_OUT_OF_RANGE,
                    beyondTheFineUnit, expression("x", quantity), currency);
        }
    }

    public Money plus(Money other) {
        Objects.requireNonNull(other, "other");
        ensureSameCurrency(other);
        ensureSameKind(other);
        try {
            return new Money(Math.addExact(amount, other.amount), currency, kind);
        } catch (ArithmeticException beyondTheFineUnit) {
            throw new ShoppingException(ShoppingException.Error.AMOUNT_OUT_OF_RANGE,
                    beyondTheFineUnit, expression("+", other.amount), currency);
        }
    }

    public Money minus(Money other) {
        Objects.requireNonNull(other, "other");
        ensureSameCurrency(other);
        long result = subtractOrRefuse(other);
        return new Money(result, currency, kind);
    }

    public long toMinor() {
        long minor = amount / 10;
        return amount % 10 < 5 ? minor : minor + 1;
    }

    public String render() {
        long minor = toMinor();
        int decimals = decimals(currency);
        long minorPer = fineUnitsPer(currency) / 10;
        String fraction = decimals == 0 ? "" : "," + pad(minor % minorPer, decimals);
        String sign = kind == Kind.discount ? MINUS : "";
        return sign + (minor / minorPer) + fraction + '\u00A0' + Currency.getInstance(currency).getSymbol(POLISH);
    }

    private long subtractOrRefuse(Money other) {
        long result;
        try {
            result = Math.subtractExact(amount, other.amount);
        } catch (ArithmeticException beyondTheFineUnit) {
            throw new ShoppingException(ShoppingException.Error.AMOUNT_OUT_OF_RANGE,
                    beyondTheFineUnit, expression("-", other.amount), currency);
        }
        if (result < 0) {
            throw new ShoppingException(ShoppingException.Error.AMOUNT_WOULD_BE_NEGATIVE,
                    other.amount, amount, currency);
        }
        return result;
    }

    private String expression(String operator, long operand) {
        return amount + " " + operator + " " + operand;
    }

    private void ensureSameCurrency(Money other) {
        if (!currency.equals(other.currency)) {
            throw new ShoppingException(ShoppingException.Error.CURRENCY_MISMATCH,
                    other.currency, currency);
        }
    }

    private void ensureSameKind(Money other) {
        if (kind != other.kind) {
            throw new ShoppingException(ShoppingException.Error.AMOUNT_KIND_MISMATCH, other.kind, kind);
        }
    }

    private static int decimals(String currency) {
        int decimals;
        try {
            decimals = Currency.getInstance(Objects.requireNonNull(currency, "currency")).getDefaultFractionDigits();
        } catch (IllegalArgumentException notACurrency) {
            throw new ShoppingException(ShoppingException.Error.CURRENCY_UNSUPPORTED, notACurrency, currency);
        }
        if (decimals < 0) {
            throw new ShoppingException(ShoppingException.Error.CURRENCY_UNSUPPORTED, currency);
        }
        return decimals;
    }

    private static long pow10(int exponent) {
        long power = 1;
        for (int digit = 0; digit < exponent; digit++) {
            power *= 10;
        }
        return power;
    }

    private static String pad(long value, int digits) {
        String text = Long.toString(value);
        return "0".repeat(Math.max(0, digits - text.length())) + text;
    }
}
