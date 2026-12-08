package shop.shopping.delivery;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

import shop.shopping.money.Money;

public record QuotedEta(
        LocalDate etaDate,
        String relative,
        String occasion,
        String cutoff,
        Cost cost,
        String freeWhen,
        EstimateReason reason,
        boolean lineShown) {

    private static final String FREE_LABEL = "za 0 zł ze %s";

    public QuotedEta {
        ensureTheLineAndTheDayAgree(lineShown, etaDate, reason);
        ensureTheDecorationsHaveTheirDay(etaDate, occasion, relative, cutoff);
        ensureNoPriceIsPrintedBesideNoDay(lineShown, cost);
        ensureFreeIsAttributable(cost, freeWhen);
        Stream.of(occasion, relative, cutoff, freeWhen).forEach(QuotedEta::ensureNotBlank);
    }

    public List<String> parts() {
        return Stream.of(occasion, relative, cutoff).filter(Objects::nonNull).toList();
    }

    public String freeLabel() {
        return freeWhen == null ? null : FREE_LABEL.formatted(freeWhen);
    }

    private static void ensureTheLineAndTheDayAgree(boolean lineShown, LocalDate etaDate, EstimateReason reason) {
        if (lineShown != (etaDate != null)) {
            throw new IllegalArgumentException("no eta date, no line, got line_shown " + lineShown + " for day " + etaDate);
        }
        if (reason != null && lineShown) {
            throw new IllegalArgumentException("a reason says why there is no day, so it never shares a line with one, got " + reason);
        }
    }

    private static void ensureTheDecorationsHaveTheirDay(
            LocalDate etaDate, String occasion, String relative, String cutoff) {
        if (etaDate == null && (occasion != null || relative != null || cutoff != null)) {
            throw new IllegalArgumentException("occasion, relative and cutoff decorate the day, so they need one, got "
                    + occasion + ", " + relative + ", " + cutoff);
        }
    }

    private static void ensureNoPriceIsPrintedBesideNoDay(boolean lineShown, Cost cost) {
        if (!lineShown && cost != null) {
            throw new IllegalArgumentException("an absent line carries only its reason, so a delivery price needs a day, got " + cost);
        }
    }

    private static void ensureFreeIsAttributable(Cost cost, String freeWhen) {
        if (freeWhen != null && (cost == null || !cost.isFree())) {
            throw new IllegalArgumentException("free delivery is attributable to a condition, so " + freeWhen
                    + " needs a cost of 0,00, got " + cost);
        }
    }

    private static void ensureNotBlank(String stated) {
        if (stated != null && stated.isBlank()) {
            throw new IllegalArgumentException("a stated word is never blank");
        }
    }

    public record Cost(long minorAmount, String currency) {

        private static final long MINOR_UNITS = 100;

        public Cost {
            Objects.requireNonNull(currency, "currency");
            if (minorAmount < 0) {
                throw new IllegalArgumentException("a cost is never negative, got " + minorAmount);
            }
            if (minorUnitsOf(currency) != MINOR_UNITS) {
                throw new IllegalArgumentException("the sentence prints PLN's two decimals, so a cost is stated in a currency of "
                        + "that scale, got " + currency);
            }
        }

        public boolean isFree() {
            return minorAmount == 0;
        }

        public String amount() {
            return (minorAmount / MINOR_UNITS) + "," + twoDigits(minorAmount % MINOR_UNITS);
        }

        private static long minorUnitsOf(String currency) {
            return Money.fineUnitsPer(currency) / 10;
        }

        private static String twoDigits(long minor) {
            return minor < 10 ? "0" + minor : Long.toString(minor);
        }
    }
}
