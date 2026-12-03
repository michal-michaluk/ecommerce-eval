package shop.shopping.delivery;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

import shop.shopping.money.Money;

/**
 * Element 06: the delivery sentence one page shows — the day the parcel arrives, the cut-off that produced it, what delivery costs
 * and the condition that made it free — or, when there is no day, no sentence at all plus a named reason (RULE-1…6).
 *
 * <p><strong>No date, no line.</strong> {@code lineShown} is true exactly when {@code etaDate} is there (RULE-1, D15), and the
 * pairing is checked once, here, so no caller can print a sentence about a day it does not have and no caller has to re-test the
 * date before printing. An absent sentence may still state why — {@code reason} is one of D20's five — and while it states it the
 * item and the page stay (RULE-2): a withdrawal is not a missing page.
 *
 * <p><strong>An absent line carries nothing but its reason — and not even that when none is known.</strong> The decorations
 * ({@code occasion}, {@code relative}, {@code cutoff}) belong to the day they decorate (RULE-3), and the price belongs to the line
 * that prints it: the page's delivery block is this sentence's, so element 03 RULE-2 removes it whole — {@code eta-unknown} of the
 * capture's own story prints no date, no cut-off and no delivery price, while the offer's own price is element 04's and stays.
 *
 * <p><strong>Free is attributable, priced is printed, unknown is silent.</strong> {@code freeWhen} ({@code SMART}) is stated only
 * beside a cost of {@code 0,00} (RULE-4): a free delivery whose condition the deployment cannot name loses the label and keeps
 * the price, and a rate that is not known at all is {@code null} — never {@code 0,00}, which is an amount the customer really pays
 * (RULE-5). {@link Cost#amount()} is the {@code pl-PL} print the wire carries — {@code "0,00"}, without the symbol, because the
 * currency is the sentence's own second field and a symbol in the number would state it twice.
 *
 * <p><strong>L1 only.</strong> The sentence commits to a <em>day</em>, not to a delivery (RULE-6, D14): nothing here borrows a
 * carrier's guarantee wording, and the promise a customer holds once an order exists is L2, which belongs to the order slices.
 *
 * @param etaDate   the quoted day — L1 — absent when there is none, and present on every shown sentence
 * @param relative  the day in the capture's relative words ({@code jutro}, {@code pojutrze}), absent when the gap is wider
 * @param occasion  the page's editorial label for that day ({@code Przed mikołajkami}), absent when the page states none
 * @param cutoff    the lane's cut-off as it is printed ({@code kup do 18:00}), absent when there is no day it produced
 * @param cost      what delivery costs on this line, absent when the rate is unknown and whenever the line is not shown
 * @param freeWhen  the condition delivery is free under ({@code SMART}), absent unless the cost is {@code 0,00}
 * @param reason    why the sentence is not shown, one of D20's five, absent exactly when it is shown
 * @param lineShown whether the page prints the sentence — true exactly when {@code etaDate} is there
 */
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

    /**
     * The words the sentence is composed from, in the capture's order — {@code ["Przed mikołajkami", "jutro",
     * "kup do 18:00"]} — each present when it is stated and skipped when it is not. The day itself is not repeated here: it is
     * {@link #etaDate()} and it is the one part every shown sentence has.
     *
     * @return the decorations of a shown sentence, empty when the sentence is not shown
     */
    public List<String> parts() {
        return Stream.of(occasion, relative, cutoff).filter(Objects::nonNull).toList();
    }

    /**
     * The condition free delivery stands on, in the capture's words ({@code za 0 zł ze SMART}), or {@code null} when no condition
     * is named — the price is printed either way (RULE-4).
     *
     * @return the label beside a cost of {@code 0,00}, absent when there is no nameable condition
     */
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

    /**
     * What delivery costs on this line, in the two facts the wire prints: the amount in the currency's minor unit and its code.
     *
     * <p>{@code minorAmount} is {@link Money#toMinor()} of the rate element 04 charges, so the one rounding step of {@code money}
     * happens where it always happens and this object holds no second representation of the same price. The kind is a charge and
     * is not read: a delivery rate is never a discount (element 04). {@link #amount()} prints the amount without grouping and
     * without a symbol — {@code "9,99"}, not {@code "9,99 zł"} — for the currency the sentence states beside it.
     *
     * @param minorAmount the amount in the currency's minor unit, {@code 0} when delivery is free
     * @param currency    the currency the amount is stated in, {@code PLN} on every page of this increment (D50)
     */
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

        /** Whether delivery is free — the only amount a named condition may stand beside (RULE-4). */
        public boolean isFree() {
            return minorAmount == 0;
        }

        /** The amount as {@code pl-PL} prints it — whole units, a comma, the two decimals: {@code "9,99"}, {@code "0,00"}. */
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
