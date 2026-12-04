package shop.shopping.delivery;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import shop.shopping.customer.Channel;
import shop.shopping.money.Money;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Element 06 as the table {@code prototypes/quoted-eta.prove.md} states it: the three families of the document — the sentence
 * (7 cases), the wording (4) and the cost (4) — <strong>15 cases, one row here for one case there</strong>, and every row asserts
 * every column of its family's expected table.
 *
 * <p>The three families are the three things the document proves: the sentence exists or it does not, and every reason of D20 is
 * carried while none is invented (RULE-1/RULE-2, {@code line_shown}, {@code shown_reason}, {@code day}); the occasion and the
 * relative word decorate the day and never replace it (RULE-3, {@code parts}, {@code line_shown}); and the cost is stated with its
 * condition or not at all (RULE-4/RULE-5, {@code cost_shown}, {@code free_label}, plus the printed {@code amount} and
 * {@code currency} the wire carries).
 *
 * <p>The sentence is never built here: every row goes through {@link QuotedEtaRender}, so the table proves what the page reads and
 * not what a test can assemble. The estimate of each row is the document's own example — dispatched {@code 2026-12-02}, quoted
 * {@code 2026-12-03}, one working day later — or a deviation the case states: a refusal of one of D20's five reasons, no answer at
 * all (element 03 {@code --eta-unknown}), and the deployment's SMART rule switched off. Wording cases #3 and #4 are the one place
 * the row reaches its column by another road: the document says {@code relative: null} on the example's own answer, while this table
 * derives {@code relative} from the two dates, so the row states a dispatch day far enough back that the derivation yields no word
 * — a choice the spec leaves open, and the reason this sentence is derived rather than stated is that no clock may be read here.
 *
 * <p>The tests outside the table pin what a row cannot: that the table is the document's own fifteen cases, and that the three
 * states RULE-1, RULE-3 and RULE-4 forbid are refused where they are built rather than printed.
 */
class QuotedEtaTest {

    @ParameterizedTest
    @MethodSource("theRowsOfTheSentence")
    void showsTheSentenceExactlyWhenItHasADay(QuotedEtaFixture.SentenceRow row) {
        QuotedEta sentence = QuotedEtaFixture.theSentenceOf(row.answer());

        assertThat(sentence.lineShown()).as("case #%d line_shown", row.caseNumber()).isEqualTo(row.lineShown());
        assertThat(sentence.reason()).as("case #%d shown_reason", row.caseNumber()).isEqualTo(row.reason());
        assertThat(sentence.etaDate()).as("case #%d day", row.caseNumber()).isEqualTo(row.day());
    }

    @ParameterizedTest
    @MethodSource("theRowsOfTheWording")
    void composesTheSentenceFromTheDecorationsAndTheDayIsAlwaysOneOfThem(QuotedEtaFixture.WordingRow row) {
        QuotedEta sentence = QuotedEtaFixture.theSentenceOf(row.answer(), row.occasion());

        assertThat(sentence.parts()).as("case #%d parts", row.caseNumber()).containsExactlyElementsOf(row.parts());
        assertThat(sentence.lineShown()).as("case #%d line_shown", row.caseNumber()).isEqualTo(row.lineShown());
        assertThat(sentence.etaDate()).as("case #%d day", row.caseNumber()).isEqualTo(QuotedEtaFixture.THE_QUOTED_DAY);
    }

    @ParameterizedTest
    @MethodSource("theRowsOfTheCost")
    void statesTheCostWithItsConditionAndPrintsNoUnknownPrice(QuotedEtaFixture.CostRow row) {
        QuotedEta sentence = QuotedEtaFixture.theSentenceOf(row);

        assertThat(sentence.cost() != null).as("case #%d cost_shown", row.caseNumber()).isEqualTo(row.costShown());
        assertThat(sentence.freeLabel()).as("case #%d free_label", row.caseNumber()).isEqualTo(row.freeLabel());
        assertThat(sentence.freeWhen()).as("case #%d free_when", row.caseNumber()).isEqualTo(row.freeWhen());
        assertThat(QuotedEtaFixture.amountOf(sentence)).as("case #%d amount", row.caseNumber()).isEqualTo(row.amount());
        assertThat(QuotedEtaFixture.currencyOf(sentence)).as("case #%d currency", row.caseNumber()).isEqualTo(row.currency());
    }

    @Test
    void carriesOneRowPerCaseOfTheDocument() {
        assertThat(QuotedEtaFixture.theRowsOfTheSentence()).as("sentence family").hasSize(7);
        assertThat(QuotedEtaFixture.theRowsOfTheWording()).as("wording family").hasSize(4);
        assertThat(QuotedEtaFixture.theRowsOfTheCost()).as("cost family").hasSize(4);
    }

    @Test
    void printsNothingButTheReasonWhenThereIsNoDay() {
        QuotedEta sentence = QuotedEtaFixture.theSentenceOf(
                QuotedEtaFixture.anAnswerRefusedWith(EstimateReason.OUT_OF_STOCK));

        assertThat(sentence.lineShown()).isFalse();
        assertThat(sentence.cost()).isNull();
        assertThat(sentence.parts()).isEmpty();
    }

    @Test
    void refusesTheStatesASentenceCannotHold() {
        assertThatThrownBy(QuotedEtaFixture::aLineShownWithoutADay).as("line_shown without a day")
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("no eta date, no line");
        assertThatThrownBy(QuotedEtaFixture::aDecorationWithoutItsDay).as("a decoration without its day")
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("decorate the day, so they need one");
        assertThatThrownBy(QuotedEtaFixture::aCostOnAnAbsentLine).as("a delivery price beside no day")
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("an absent line carries only its reason");
        assertThatThrownBy(QuotedEtaFixture::aConditionBesideAPaidDelivery).as("free beside a paid delivery")
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("free delivery is attributable");
    }

    @Test
    void refusesACostInACurrencyTheSentenceCannotPrint() {
        assertThatThrownBy(QuotedEtaFixture::aCostInYen).as("a currency of another scale")
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("currency of that scale");
    }

    static Stream<QuotedEtaFixture.SentenceRow> theRowsOfTheSentence() {
        return QuotedEtaFixture.theRowsOfTheSentence();
    }

    static Stream<QuotedEtaFixture.WordingRow> theRowsOfTheWording() {
        return QuotedEtaFixture.theRowsOfTheWording();
    }

    static Stream<QuotedEtaFixture.CostRow> theRowsOfTheCost() {
        return QuotedEtaFixture.theRowsOfTheCost();
    }

    /**
     * The document's example and the deviations its cases state, as one factory per deviation — nothing here renders a sentence by
     * hand, and the four states RULE-1/RULE-3/RULE-4 forbid are assembled only here, where they are meant to be refused.
     */
    public static final class QuotedEtaFixture {

        public static final LocalDate THE_QUOTED_DAY = LocalDate.of(2026, 12, 3);

        private static final LocalDate THE_DISPATCH_DAY = LocalDate.of(2026, 12, 2);

        private static final LocalDate A_DISPATCH_DAY_FIVE_DAYS_EARLIER = LocalDate.of(2026, 11, 28);

        private static final LocalTime THE_CUT_OFF = LocalTime.of(18, 0);

        private static final String THE_OCCASION = "Przed mikołajkami";

        private static final String THE_CALENDAR = "PL-2026w48";

        private static final String PLN = "PLN";

        private QuotedEtaFixture() {
        }

        /** The document's example: dispatched {@code 2026-12-02}, quoted {@code 2026-12-03} — the gap {@code jutro} names. */
        public static EstimateAnswer aDatedAnswer() {
            return dispatchedOn(THE_DISPATCH_DAY);
        }

        /** Cases #3 and #4 of the wording family: a dispatch day the relative words no longer reach. */
        public static EstimateAnswer aDatedAnswerFromFiveDaysEarlier() {
            return dispatchedOn(A_DISPATCH_DAY_FIVE_DAYS_EARLIER);
        }

        /** Case #2 of the sentence family: the page is painted and no estimate was obtained at all (element 03 {@code --eta-unknown}). */
        public static EstimateAnswer anAnswerThatSaysNothing() {
            return null;
        }

        /** Cases #3–#7 of the sentence family: one of D20's five, and never a date beside it. */
        public static EstimateAnswer anAnswerRefusedWith(EstimateReason reason) {
            return EstimateAnswer.refused(reason, List.of(), DeliveryTimeConfigurationFixture.VERSION);
        }

        /** The sentence of a row of the sentence family, under the deployment's own rate and the capture's cut-off. */
        public static QuotedEta theSentenceOf(EstimateAnswer answer) {
            return aRenderer().render(answer, aFreeShipment(), THE_CUT_OFF, null);
        }

        /** The sentence of a row of the wording family, under the occasion the case states. */
        public static QuotedEta theSentenceOf(EstimateAnswer answer, String occasion) {
            return aRenderer().render(answer, aFreeShipment(), THE_CUT_OFF, occasion);
        }

        /** The sentence of a row of the cost family, with the rate, the amount and the rule that row states. */
        public static QuotedEta theSentenceOf(CostRow row) {
            return new QuotedEtaRender(row.rates()).render(aDatedAnswer(), row.cost(), THE_CUT_OFF, THE_OCCASION);
        }

        /** The amount the wire prints for a sentence, absent when the sentence holds no cost at all. */
        public static String amountOf(QuotedEta sentence) {
            return sentence.cost() == null ? null : sentence.cost().amount();
        }

        /** The currency the wire prints beside that amount, absent when the sentence holds no cost at all. */
        public static String currencyOf(QuotedEta sentence) {
            return sentence.cost() == null ? null : sentence.cost().currency();
        }

        /** RULE-1 forbids it: a line the page prints about a day the answer never had. */
        public static QuotedEta aLineShownWithoutADay() {
            return new QuotedEta(null, null, null, null, null, null, null, true);
        }

        /** RULE-3 forbids it: a decoration standing where its day should be. */
        public static QuotedEta aDecorationWithoutItsDay() {
            return new QuotedEta(null, "jutro", THE_OCCASION, null, null, null, EstimateReason.OUT_OF_STOCK, false);
        }

        /** RULE-1 forbids it: a delivery price printed beside no day — element 03 RULE-2 removes the whole line. */
        public static QuotedEta aCostOnAnAbsentLine() {
            return new QuotedEta(null, null, null, null, aFreeCost(), null, EstimateReason.OUT_OF_STOCK, false);
        }

        /** RULE-4 forbids it: a free condition beside a delivery the customer pays for. */
        public static QuotedEta aConditionBesideAPaidDelivery() {
            return new QuotedEta(THE_QUOTED_DAY, null, null, null, aPaidCost(), "SMART", null, true);
        }

        /** A currency the sentence cannot print: yen's zero decimals are a print rule this object does not have. */
        public static QuotedEta.Cost aCostInYen() {
            return new QuotedEta.Cost(1234, "JPY");
        }

        static Stream<SentenceRow> theRowsOfTheSentence() {
            return Stream.of(
                    new SentenceRow(1, aDatedAnswer(), true, null, THE_QUOTED_DAY),
                    new SentenceRow(2, anAnswerThatSaysNothing(), false, null, null),
                    new SentenceRow(3, anAnswerRefusedWith(EstimateReason.OUT_OF_STOCK), false, EstimateReason.OUT_OF_STOCK, null),
                    new SentenceRow(4, anAnswerRefusedWith(EstimateReason.CUSTOM_ORDER), false, EstimateReason.CUSTOM_ORDER, null),
                    new SentenceRow(5, anAnswerRefusedWith(EstimateReason.NO_LEG_DATA), false, EstimateReason.NO_LEG_DATA, null),
                    new SentenceRow(6, anAnswerRefusedWith(EstimateReason.NO_CUTOFF_CONFIGURED), false,
                            EstimateReason.NO_CUTOFF_CONFIGURED, null),
                    new SentenceRow(7, anAnswerRefusedWith(EstimateReason.UNAVAILABLE), false, EstimateReason.UNAVAILABLE, null));
        }

        static Stream<WordingRow> theRowsOfTheWording() {
            return Stream.of(
                    new WordingRow(1, aDatedAnswer(), THE_OCCASION,
                            List.of(THE_OCCASION, "jutro", "kup do 18:00"), true),
                    new WordingRow(2, aDatedAnswer(), null, List.of("jutro", "kup do 18:00"), true),
                    new WordingRow(3, aDatedAnswerFromFiveDaysEarlier(), THE_OCCASION,
                            List.of(THE_OCCASION, "kup do 18:00"), true),
                    new WordingRow(4, aDatedAnswerFromFiveDaysEarlier(), null, List.of("kup do 18:00"), true));
        }

        static Stream<CostRow> theRowsOfTheCost() {
            return Stream.of(
                    new CostRow(1, theRates(), aFreeShipment(), true, "SMART", "za 0 zł ze SMART", "0,00", PLN),
                    new CostRow(2, theRates(), aPricedShipment(), true, null, null, "9,99", PLN),
                    new CostRow(3, theRates(), null, false, null, null, null, null),
                    new CostRow(4, theRatesWithoutTheSmartRule(), aFreeShipment(), true, null, null, "0,00", PLN));
        }

        /** One row of `the sentence is shown only when a date exists`: the line, the reason it carries and the day it prints. */
        public record SentenceRow(int caseNumber, EstimateAnswer answer, boolean lineShown, EstimateReason reason, LocalDate day) {
        }

        /** One row of `the occasion decorates the day, it never replaces it`: the parts the sentence is composed from. */
        public record WordingRow(int caseNumber, EstimateAnswer answer, String occasion, List<String> parts, boolean lineShown) {

            public WordingRow {
                parts = List.copyOf(parts);
            }
        }

        /** One row of `cost and its condition are stated together`: the rate, the amount, its condition and its label. */
        public record CostRow(
                int caseNumber, DeliveryRates rates, Money cost, boolean costShown, String freeWhen, String freeLabel,
                String amount, String currency) {
        }

        private static QuotedEtaRender aRenderer() {
            return new QuotedEtaRender(theRates());
        }

        private static DeliveryRates theRates() {
            return DeliveryRates.defaultRates();
        }

        private static DeliveryRates theRatesWithoutTheSmartRule() {
            return new DeliveryRates(theRates().ratePerShipment(), false);
        }

        private static Money aFreeShipment() {
            return theRates().rateFor(Channel.smart, PLN);
        }

        private static Money aPricedShipment() {
            return theRates().rateFor(Channel.standard, PLN);
        }

        private static QuotedEta.Cost aFreeCost() {
            return new QuotedEta.Cost(0, PLN);
        }

        private static QuotedEta.Cost aPaidCost() {
            return new QuotedEta.Cost(theRates().ratePerShipment() / 10, PLN);
        }

        private static EstimateAnswer dispatchedOn(LocalDate dispatchDay) {
            return EstimateAnswer.dated(dispatchDay, (int) ChronoUnit.DAYS.between(dispatchDay, THE_QUOTED_DAY),
                    THE_CALENDAR, THE_QUOTED_DAY, DeliveryTimeConfigurationFixture.VERSION);
        }
    }
}
