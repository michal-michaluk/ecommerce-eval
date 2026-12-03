package shop.shopping.delivery;

import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.Objects;

import shop.shopping.money.Money;

/**
 * Element 06's one place of assembly: the estimate element 07 answered, the delivery price element 04 charges, the lane's cut-off
 * and the page's editorial label become the {@link QuotedEta} the page prints.
 *
 * <p><strong>It renders, it does not compute.</strong> The day arrives in the {@link EstimateAnswer}, the money arrives already
 * charged by {@link DeliveryRates#rateFor} — the channel and the currency are the caller's two facts and not the sentence's, and
 * repeating that pricing here would be a second place where delivery can cost something — and the cut-off is the lane's, handed
 * in. What is left is what the customer reads: the relative word, the {@code kup do …} of the cut-off, the {@code pl-PL} amount and
 * the free condition. <strong>No clock is read</strong>: {@link #relativeOf} derives the word from the two dates the answer
 * already carries — the dispatch day and the quoted day — so the same answer prints the same sentence whenever it is rendered,
 * and a deployment in another time zone changes nothing.
 *
 * <p><strong>No day, no line, and nothing of a line.</strong> An answer carrying no day — and no answer at all, which is the page
 * painted while the estimate was not obtained — renders as an absent line: the reason travels when there is one, and the price, the
 * cut-off and the occasion do not. They all belong to the delivery block this sentence <em>is</em>, so element 03 RULE-2 removes
 * the block whole; the offer's own price is element 04's and never stood here.
 *
 * <p><strong>Free needs a name.</strong> {@code freeWhen} is {@code SMART} exactly when the rate is {@code 0,00} <em>and</em> this
 * deployment's {@link DeliveryRates#freeWhenSmart()} rule holds: free delivery the deployment cannot attribute to a condition keeps
 * its price and loses its label (RULE-4). A rate that never arrived stays {@code null} — {@code null} is not {@code 0,00} (RULE-5).
 *
 * @param rates the delivery rates the free condition is read from — the amount itself arrives already charged by them
 */
public record QuotedEtaRender(DeliveryRates rates) {

    private static final String JUTRO = "jutro";

    private static final String POJUTRZE = "pojutrze";

    private static final String CUT_OFF = "kup do %02d:%02d";

    private static final String SMART = "SMART";

    public QuotedEtaRender {
        Objects.requireNonNull(rates, "rates");
    }

    /**
     * The sentence of one page: the day the estimate answers with its decorations, or the named absence of a day.
     *
     * @param answer   what element 07 answered for this shipment, absent when no estimate was obtained at all
     * @param cost     what delivery is charged this customer, absent when the rate is unknown and unused on an absent line
     * @param cutoff   the lane's cut-off — the last confirm time that still dispatches the day, absent when no lane is known
     * @param occasion the page's editorial label for the day ({@code Przed mikołajkami}), absent when the page states none
     * @return the sentence, shown exactly when the answer holds a day
     */
    public QuotedEta render(EstimateAnswer answer, Money cost, LocalTime cutoff, String occasion) {
        return answer == null || answer.etaDate() == null
                ? anAbsentLine(answer)
                : aShownLine(answer, chargedOf(cost), cutoff, occasion);
    }

    private static QuotedEta anAbsentLine(EstimateAnswer answer) {
        return new QuotedEta(null, null, null, null, null, null, answer == null ? null : answer.reason(), false);
    }

    private QuotedEta aShownLine(EstimateAnswer answer, QuotedEta.Cost cost, LocalTime cutoff, String occasion) {
        return new QuotedEta(answer.etaDate(), relativeOf(answer), occasion, cutoffOf(cutoff), cost, freeWhenOf(cost), null, true);
    }

    private static QuotedEta.Cost chargedOf(Money cost) {
        return cost == null ? null : new QuotedEta.Cost(cost.toMinor(), cost.currency());
    }

    /**
     * The quoted day in the capture's relative words: {@code jutro} for the day after the dispatch day, {@code pojutrze} for the
     * one after that, and nothing when the walk crossed a weekend or a holiday and the gap is no longer a word the sentence can say.
     */
    private static String relativeOf(EstimateAnswer answer) {
        if (answer.dispatchDay() == null) {
            return null;
        }
        return switch ((int) ChronoUnit.DAYS.between(answer.dispatchDay(), answer.etaDate())) {
            case 1 -> JUTRO;
            case 2 -> POJUTRZE;
            default -> null;
        };
    }

    private static String cutoffOf(LocalTime cutoff) {
        return cutoff == null ? null : CUT_OFF.formatted(cutoff.getHour(), cutoff.getMinute());
    }

    private String freeWhenOf(QuotedEta.Cost cost) {
        return cost != null && cost.isFree() && rates.freeWhenSmart() ? SMART : null;
    }
}
