package shop.shopping.checkout;

import java.time.Instant;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import shop.shopping.delivery.DeliveryMethod;
import shop.shopping.delivery.DeliveryMethodKind;
import shop.shopping.offer.Availability;
import shop.shopping.handover.Handover;
import shop.shopping.handover.HandoverFixture;
import shop.shopping.money.Money;
import shop.shopping.money.MoneyFixture;
import shop.shopping.money.Totals;
import shop.shopping.offer.ItemAvailability;
import shop.shopping.offer.OfferContent;
import shop.shopping.offer.OfferIdentity;
import shop.shopping.offer.OfferPrice;
import shop.shopping.offer.OfferUnreadable;
import shop.shopping.offer.OfferVariants;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Element 08 as a table (RP-1…RP-9): every row states the reads, the chosen method and the three amounts of the handover, so a test
 * reads in the vocabulary of the scenario it proves. Each row asserts the per-line {@code handoverPrice}, {@code currentPrice} and
 * {@code lineTotal}, the three repriced totals, the three signed differences and the blocked set, and every row also proves the
 * identity {@code difference.totalWithDelivery = difference.productValue + difference.delivery} in signed fine units — which is the
 * only form in which it can hold, since {@code Money} may not go negative (RULE-6) and the directions of the three parts differ.
 *
 * <p>The rows are the spec's own: RP-1 a dearer method replacing the handover's delivery (D16), RP-2 a {@code 0,00 zł} delivery,
 * RP-3/RP-4 the checkout screen's {@code 162,92}, RP-5 a failed read that keeps its price and still blocks (RULE-3), RP-6 a removed
 * offer contributing {@code 0} (RULE-4), RP-7 an answer in another currency kept as stale without converting (B-3), RP-8 the
 * tenths digit, RP-9 the default variant before a method is chosen. The rows outside the table pin what a row cannot:
 * a provider that refused the read rather than falling silent (the same B-2 line, because the boundary is what the customer may
 * do next), an answer carrying no price at all, and a removal the content states itself (element 04's {@code unavailable}) as well
 * as one the port answers with nothing;
 * {@code lineTotal = currentPrice × quantity} at a quantity above one (RULE-1), an answer that reports no stock still being a
 * priced answer (element 08 §Branches, "no fourth class"), a read that answers about an offer the handover did not select
 * (RULE-2) and the one rounding step staying at the render (RULE-7).
 */
class CheckoutRepricingTest {

    @ParameterizedTest(name = "{0}")
    @MethodSource("theRows")
    void repricesEveryLineAsTheRowStatesIt(CheckoutRepricingFixture.Row table) {
        Repricing answer = table.answer();

        assertThat(answer.lines()).extracting(line -> line.currentPrice().amount())
                .containsExactlyElementsOf(table.currentPrices());
        assertThat(answer.lines()).extracting(line -> line.lineTotal().amount())
                .containsExactlyElementsOf(table.lineTotals());
        assertThat(answer.lines()).extracting(RepricedLine::state).containsExactlyElementsOf(table.states());
        assertThat(answer.lines()).extracting(RepricedLine::handoverPrice)
                .containsExactlyElementsOf(handoverPricesOf(table.handover()));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("theRows")
    void answersTheTotalsTheDifferencesAndTheBlockedIdsTheRowStates(CheckoutRepricingFixture.Row table) {
        Repricing answer = table.answer();
        Totals totals = answer.repricedTotals();
        Difference difference = answer.difference();
        Difference expected = table.difference();

        assertThat(totals.productValue().amount()).isEqualTo(table.productValue());
        assertThat(totals.delivery().amount()).isEqualTo(table.delivery());
        assertThat(totals.totalWithDelivery().amount()).isEqualTo(table.total());
        assertThat(difference.productValue()).isEqualTo(expected.productValue());
        assertThat(difference.delivery()).isEqualTo(expected.delivery());
        assertThat(difference.totalWithDelivery()).isEqualTo(expected.totalWithDelivery());
        assertThat(answer.blocked()).containsExactlyElementsOf(table.blocked());
        assertThat(signedAmount(difference.totalWithDelivery()))
                .isEqualTo(signedAmount(difference.productValue()) + signedAmount(difference.delivery()));
    }

    @Test
    void repricesAgainstTheReadsPriceAndStatesNoDiscountBecauseTheSharedOfferStatesNone() {
        Repricing answer = CheckoutRepricingFixture.aDiscountedHandoverRepriced();
        RepricedLine line = answer.lines().getFirst();

        assertThat(line.handoverPrice().amount()).isEqualTo(99890);
        assertThat(line.currentPrice().amount()).isEqualTo(95990);
        assertThat(line.discount().amount()).isZero();
        assertThat(line.discount().kind()).isEqualTo(Money.Kind.discount);
        assertThat(line.lineTotal().amount()).isEqualTo(95990);
        assertThat(answer.repricedTotals().discountValue().amount()).isEqualTo(10000);
        assertThat(answer.difference().productValue()).isEqualTo(CheckoutRepricingFixture.cheaper(3900));
    }

    @Test
    void carriesTheProductNumberTheProviderStatesAndTheOfferNumberWhenItStatesNone() {
        Repricing answer = CheckoutRepricingFixture.aHandoverAnsweredBy(
                List.of(CheckoutRepricingFixture.pricedWith(CheckoutRepricingFixture.X_WING, "75423", 99890),
                        CheckoutRepricingFixture.priced(CheckoutRepricingFixture.FALCON, 64990)));

        assertThat(answer.lines()).extracting(RepricedLine::productNumber)
                .containsExactly("75423", CheckoutRepricingFixture.FALCON);
        assertThat(answer.lines()).extracting(RepricedLine::name)
                .containsExactly("LEGO Star Wars X-Wing", "LEGO Sokół Millennium");
        assertThat(answer.blocked()).isEmpty();
    }

    @Test
    void statesARefusedAndAnUnansweredReadAsTheOneFailedLineElement08BNames() {
        Repricing refused = CheckoutRepricingFixture.aHandoverAnsweredBy(
                List.of(CheckoutRepricingFixture.priced(CheckoutRepricingFixture.X_WING, 99890),
                        CheckoutRepricingFixture.refused(CheckoutRepricingFixture.FALCON)));
        Repricing silent = CheckoutRepricingFixture.aHandoverAnsweredBy(
                List.of(CheckoutRepricingFixture.priced(CheckoutRepricingFixture.X_WING, 99890),
                        CheckoutRepricingFixture.silent(CheckoutRepricingFixture.FALCON)));

        assertThat(refused).isEqualTo(silent);
        RepricedLine failed = refused.lines().getLast();
        assertThat(failed.state()).isEqualTo(RepricedLine.State.stale);
        assertThat(failed.currentPrice().amount()).isEqualTo(64990);
        assertThat(failed.lineTotal().amount()).isEqualTo(64990);
        assertThat(failed.productNumber()).isNull();
        assertThat(refused.difference().productValue()).isEqualTo(CheckoutRepricingFixture.same());
        assertThat(refused.blocked()).containsExactly(CheckoutRepricingFixture.FALCON);
    }

    @Test
    void keepsTheHandoverPairForAnOfferTheProviderStatesNoPriceFor() {
        Repricing answer = CheckoutRepricingFixture.aHandoverAnsweredBy(
                List.of(CheckoutRepricingFixture.priced(CheckoutRepricingFixture.X_WING, 99890),
                        CheckoutRepricingFixture.unpriced(CheckoutRepricingFixture.FALCON)));
        RepricedLine unpriced = answer.lines().getLast();

        assertThat(unpriced.state()).isEqualTo(RepricedLine.State.stale);
        assertThat(unpriced.currentPrice().amount()).isEqualTo(64990);
        assertThat(unpriced.lineTotal().amount()).isEqualTo(64990);
        assertThat(unpriced.productNumber()).isEqualTo(CheckoutRepricingFixture.FALCON);
        assertThat(answer.blocked()).isEmpty();
    }

    @Test
    void statesBothSpellingsOfARemovalAsTheOneUnavailableLine() {
        Repricing absent = CheckoutRepricingFixture.aHandoverAnsweredBy(
                List.of(CheckoutRepricingFixture.priced(CheckoutRepricingFixture.X_WING, 99890),
                        CheckoutRepricingFixture.removed(CheckoutRepricingFixture.FALCON)));
        Repricing flagged = CheckoutRepricingFixture.aHandoverAnsweredBy(
                List.of(CheckoutRepricingFixture.priced(CheckoutRepricingFixture.X_WING, 99890),
                        CheckoutRepricingFixture.withdrawn(CheckoutRepricingFixture.FALCON)));

        assertThat(flagged).isEqualTo(absent);
        assertThat(absent.lines().getLast().state()).isEqualTo(RepricedLine.State.unavailable);
    }

    @Test
    void statesAnOmissionAsAnUnavailableLineThatBlocksAndKeepsTheHandoverPrice() {
        Repricing answer = CheckoutRepricingFixture.aHandoverAnsweredBy(
                List.of(CheckoutRepricingFixture.priced(CheckoutRepricingFixture.X_WING, 99890),
                        CheckoutRepricingFixture.removed(CheckoutRepricingFixture.FALCON)));
        RepricedLine removed = answer.lines().getLast();

        assertThat(removed.state()).isEqualTo(RepricedLine.State.unavailable);
        assertThat(removed.currentPrice().amount()).isEqualTo(64990);
        assertThat(removed.lineTotal().amount()).isZero();
        assertThat(removed.productNumber()).isNull();
        assertThat(removed.name()).isNull();
        assertThat(answer.blocked()).containsExactly(CheckoutRepricingFixture.FALCON);
    }

    @Test
    void multipliesTheReadPriceByTheQuantityAndKeepsTheHandoversTotalWhenTheReadFailed() {
        Repricing repriced = CheckoutRepricingFixture.aTwoUnitHandoverRepriced(
                List.of(CheckoutRepricingFixture.priced(CheckoutRepricingFixture.X_WING, 95990)));
        Repricing stale = CheckoutRepricingFixture.aTwoUnitHandoverRepriced(
                List.of(CheckoutRepricingFixture.silent(CheckoutRepricingFixture.X_WING)));

        assertThat(repriced.lines().getFirst().lineTotal().amount()).isEqualTo(191980);
        assertThat(repriced.lines().getFirst().handoverPrice().amount()).isEqualTo(99890);
        assertThat(repriced.difference().productValue()).isEqualTo(CheckoutRepricingFixture.cheaper(7800));
        assertThat(stale.lines().getFirst().lineTotal().amount()).isEqualTo(199780);
        assertThat(stale.lines().getFirst().currentPrice().amount()).isEqualTo(99890);
        assertThat(stale.blocked()).containsExactly(CheckoutRepricingFixture.X_WING);
    }

    @Test
    void repricesAnAnswerWithoutStockBecauseTheStockIsNotThisElementsQuestion() {
        Repricing answer = CheckoutRepricingFixture.aHandoverAnsweredBy(
                List.of(CheckoutRepricingFixture.priced(CheckoutRepricingFixture.X_WING, 99890),
                        CheckoutRepricingFixture.outOfStock(CheckoutRepricingFixture.FALCON, 63990)));

        assertThat(answer.lines().getLast().state()).isEqualTo(RepricedLine.State.repriced);
        assertThat(answer.lines().getLast().lineTotal().amount()).isEqualTo(63990);
        assertThat(answer.blocked()).isEmpty();
    }

    @Test
    void ignoresAnAnswerForAnOfferTheHandoverDidNotSelectAndRefusesTwoAnswersForOne() {
        Repricing selectedOnly = CheckoutRepricingFixture.aHandoverAnsweredBy(
                List.of(CheckoutRepricingFixture.priced(CheckoutRepricingFixture.X_WING, 99890),
                        CheckoutRepricingFixture.priced(CheckoutRepricingFixture.FALCON, 64990)));
        Repricing withAnExtra = CheckoutRepricingFixture.aHandoverAnsweredBy(
                List.of(CheckoutRepricingFixture.priced("OF-9999", 1000),
                        CheckoutRepricingFixture.priced(CheckoutRepricingFixture.FALCON, 64990),
                        CheckoutRepricingFixture.priced(CheckoutRepricingFixture.X_WING, 99890)));

        assertThat(withAnExtra).isEqualTo(selectedOnly);
        assertThatThrownBy(() -> CheckoutRepricing.reprice(CheckoutRepricingFixture.theBaseHandover(),
                List.of(CheckoutRepricingFixture.priced(CheckoutRepricingFixture.X_WING, 99890),
                        CheckoutRepricingFixture.priced(CheckoutRepricingFixture.X_WING, 1000)), null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void keepsEveryAmountInFineUnitsSoTheOnlyRoundingStepStaysAtTheRender() {
        Totals totals = CheckoutRepricingFixture.theRoundingIllustration().repricedTotals();

        assertThat(totals.productValue().amount()).isEqualTo(164885);
        assertThat(totals.delivery().amount()).isEqualTo(10495);
        assertThat(totals.totalWithDelivery().amount()).isEqualTo(175380);
        assertThat(totals.productValue().toMinor()).isEqualTo(16489);
        assertThat(totals.delivery().toMinor()).isEqualTo(1050);
        assertThat(totals.totalWithDelivery().toMinor()).isEqualTo(17538);
        assertThat(totals.totalWithDelivery().toMinor() - totals.productValue().toMinor()).isEqualTo(1049);
    }

    static Stream<CheckoutRepricingFixture.Row> theRows() {
        return CheckoutRepricingFixture.rows();
    }

    private static List<Money> handoverPricesOf(Handover handover) {
        return handover.selection().stream().map(Handover.Line::currentPrice).toList();
    }

    private static long signedAmount(Difference.Movement movement) {
        return switch (movement.direction()) {
            case cheaper -> -movement.amount().amount();
            case dearer -> movement.amount().amount();
            case same -> 0;
        };
    }

    /**
     * The handover, the read answers, the chosen method and the expected numbers of every row, all built here because a payload is
     * wider than two parameters ({@code test.new-needs-factory}).
     */
    public static final class CheckoutRepricingFixture {

        static final String PLN = MoneyFixture.PLN;
        static final String X_WING = "OF-1001";
        static final String FALCON = "OF-1002";
        static final String SELLER = HandoverFixture.SELLER;
        static final long REVISION = 7;

        private static final long BASE_PRODUCT_VALUE = 164880;
        private static final long BASE_DELIVERY = 9990;

        private CheckoutRepricingFixture() {
        }

        static Stream<Row> rows() {
            Handover base = theBaseHandover();
            List<OfferAnswer> unchanged = List.of(priced(X_WING, 99890), priced(FALCON, 64990));
            List<OfferAnswer> falconAt63030 = List.of(priced(X_WING, 99890), priced(FALCON, 63030));

            return Stream.of(
                    new Row("RP-1 both unchanged, method 10,49", base, unchanged, aMethod(10490),
                            List.of(99890L, 64990L), List.of(99890L, 64990L),
                            List.of(RepricedLine.State.repriced, RepricedLine.State.repriced),
                            164880, 10490, 175370, difference(same(), dearer(500), dearer(500)), List.of()),
                    new Row("RP-2 both unchanged, method 0", base, unchanged, aMethod(0),
                            List.of(99890L, 64990L), List.of(99890L, 64990L),
                            List.of(RepricedLine.State.repriced, RepricedLine.State.repriced),
                            164880, 0, 164880, difference(same(), cheaper(9990), cheaper(9990)), List.of()),
                    new Row("RP-3 OF-1002 at 63030, method 10,49", base, falconAt63030, aMethod(10490),
                            List.of(99890L, 63030L), List.of(99890L, 63030L),
                            List.of(RepricedLine.State.repriced, RepricedLine.State.repriced),
                            162920, 10490, 173410, difference(cheaper(1960), dearer(500), cheaper(1460)), List.of()),
                    new Row("RP-4 OF-1002 at 63030, method 0", base, falconAt63030, aMethod(0),
                            List.of(99890L, 63030L), List.of(99890L, 63030L),
                            List.of(RepricedLine.State.repriced, RepricedLine.State.repriced),
                            162920, 0, 162920, difference(cheaper(1960), cheaper(9990), cheaper(11950)), List.of()),
                    new Row("RP-5 OF-1001 read fails, method 10,49", base,
                            List.of(silent(X_WING), priced(FALCON, 63030)), aMethod(10490),
                            List.of(99890L, 63030L), List.of(99890L, 63030L),
                            List.of(RepricedLine.State.stale, RepricedLine.State.repriced),
                            162920, 10490, 173410, difference(cheaper(1960), dearer(500), cheaper(1460)),
                            List.of(X_WING)),
                    new Row("RP-6 OF-1002 removed, method 10,49", base, List.of(priced(X_WING, 99890)), aMethod(10490),
                            List.of(99890L, 64990L), List.of(99890L, 0L),
                            List.of(RepricedLine.State.repriced, RepricedLine.State.unavailable),
                            99890, 10490, 110380, difference(cheaper(64990), dearer(500), cheaper(64490)),
                            List.of(FALCON)),
                    new Row("RP-7 OF-1002 answers in EUR, method 10,49", base,
                            List.of(priced(X_WING, 99890), pricedInEur(FALCON, 25100)), aMethod(10490),
                            List.of(99890L, 64990L), List.of(99890L, 64990L),
                            List.of(RepricedLine.State.repriced, RepricedLine.State.stale),
                            164880, 10490, 175370, difference(same(), dearer(500), dearer(500)), List.of()),
                    new Row("RP-8 OF-1002 at 64995, method 9990", base,
                            List.of(priced(X_WING, 99890), priced(FALCON, 64995)), aMethod(9990),
                            List.of(99890L, 64995L), List.of(99890L, 64995L),
                            List.of(RepricedLine.State.repriced, RepricedLine.State.repriced),
                            164885, 9990, 174875, difference(dearer(5), same(), dearer(5)), List.of()),
                    new Row("RP-9 both unchanged, no method chosen", base, unchanged, null,
                            List.of(99890L, 64990L), List.of(99890L, 64990L),
                            List.of(RepricedLine.State.repriced, RepricedLine.State.repriced),
                            164880, 9990, 174870, difference(same(), same(), same()), List.of()));
        }

        static Handover theBaseHandover() {
            return handoverOf(List.of(xWingLine(), falconLine()), HandoverFixture.totalsOf(BASE_PRODUCT_VALUE, 0, BASE_DELIVERY));
        }

        static Repricing aHandoverAnsweredBy(List<OfferAnswer> reads) {
            return CheckoutRepricing.reprice(theBaseHandover(), reads, null);
        }

        static Repricing aDiscountedHandoverRepriced() {
            Handover handover = handoverOf(List.of(aDiscountedLine()), HandoverFixture.totalsOf(99890, 10000, BASE_DELIVERY));
            return CheckoutRepricing.reprice(handover, List.of(priced(X_WING, 95990)), null);
        }

        static Repricing aTwoUnitHandoverRepriced(List<OfferAnswer> reads) {
            Handover handover = handoverOf(List.of(aLineOf(X_WING, 99890, 2)),
                    HandoverFixture.totalsOf(199780, 0, BASE_DELIVERY));
            return CheckoutRepricing.reprice(handover, reads, null);
        }

        static Repricing theRoundingIllustration() {
            Handover handover = handoverOf(List.of(aLineOf(X_WING, 164885, 1)),
                    HandoverFixture.totalsOf(164885, 0, 10495));
            return CheckoutRepricing.reprice(handover, List.of(priced(X_WING, 164885)), null);
        }

        static Difference.Movement same() {
            return new Difference.Movement(DifferenceDirection.same, Money.zero(PLN));
        }

        static Difference.Movement cheaper(long amount) {
            return new Difference.Movement(DifferenceDirection.cheaper, new Money(amount, PLN));
        }

        static Difference.Movement dearer(long amount) {
            return new Difference.Movement(DifferenceDirection.dearer, new Money(amount, PLN));
        }

        static Difference difference(Difference.Movement productValue, Difference.Movement delivery,
                Difference.Movement totalWithDelivery) {
            return new Difference(productValue, delivery, totalWithDelivery);
        }

        static DeliveryMethod aMethod(long price) {
            return new DeliveryMethod("COURIER", "Courier", DeliveryMethodKind.address, new Money(price, PLN), null, true,
                    "1-2 dni robocze", List.of());
        }

        static OfferAnswer priced(String offerId, long amount) {
            return OfferAnswer.answered(offerId, contentOf(offerId, null, ItemAvailability.available,
                    new OfferPrice(new Money(amount, PLN), null, null)));
        }

        static OfferAnswer pricedWith(String offerId, String productNumber, long amount) {
            return OfferAnswer.answered(offerId, contentOf(offerId, productNumber, ItemAvailability.available,
                    new OfferPrice(new Money(amount, PLN), null, null)));
        }

        static OfferAnswer pricedInEur(String offerId, long amount) {
            return OfferAnswer.answered(offerId, contentOf(offerId, null, ItemAvailability.available,
                    new OfferPrice(new Money(amount, "EUR"), null, null)));
        }

        static OfferAnswer outOfStock(String offerId, long amount) {
            return OfferAnswer.answered(offerId, contentOf(offerId, null, ItemAvailability.outOfStock,
                    new OfferPrice(new Money(amount, PLN), null, null)));
        }

        static OfferAnswer unpriced(String offerId) {
            return OfferAnswer.answered(offerId, contentOf(offerId, null, ItemAvailability.available, null));
        }

        static OfferAnswer withdrawn(String offerId) {
            return OfferAnswer.answered(offerId, contentOf(offerId, null, ItemAvailability.unavailable,
                    new OfferPrice(new Money(64990, PLN), null, null)));
        }

        static OfferAnswer refused(String offerId) {
            return OfferAnswer.unreadable(offerId, OfferUnreadable.Reason.refused);
        }

        static OfferAnswer silent(String offerId) {
            return OfferAnswer.unreadable(offerId, OfferUnreadable.Reason.unanswered);
        }

        static OfferAnswer removed(String offerId) {
            return OfferAnswer.absent(offerId);
        }

        private static OfferContent contentOf(String offerId, String productNumber, ItemAvailability availability,
                OfferPrice price) {
            return new OfferContent(new OfferIdentity(offerId, productNumber, nameOf(offerId), null, null, null),
                    OfferVariants.singleVariant(), price, availability, null, null, null, List.of(), List.of(), null,
                    null, null, null, null);
        }

        private static Handover handoverOf(List<Handover.Line> selection, Totals totals) {
            String basketId = HandoverFixture.BASKET_ID;
            return new Handover(basketId, basketId, HandoverFixture.CUSTOMER_ID, PLN, REVISION, HandoverFixture.CREATED_AT,
                    Handover.contentDigestOf(basketId, HandoverFixture.CUSTOMER_ID, selection, totals), selection, totals,
                    HandoverFixture.aDeliveryEstimate());
        }

        private static Handover.Line xWingLine() {
            return aLineOf(X_WING, 99890, 1);
        }

        private static Handover.Line falconLine() {
            return aLineOf(FALCON, 64990, 1);
        }

        private static Handover.Line aDiscountedLine() {
            return new Handover.Line(X_WING, SELLER, 1, Availability.available(), new Money(99890, PLN),
                    new Money(10000, PLN, Money.Kind.discount), new Money(99890, PLN));
        }

        private static Handover.Line aLineOf(String offerId, long amount, int quantity) {
            return new Handover.Line(offerId, SELLER, quantity, Availability.available(), new Money(amount, PLN),
                    new Money(0, PLN, Money.Kind.discount), new Money(amount, PLN).times(quantity));
        }

        private static String nameOf(String offerId) {
            return offerId.equals(FALCON) ? "LEGO Sokół Millennium" : "LEGO Star Wars X-Wing";
        }

        /**
         * One row of the table: the inputs to re-price and the numbers element 08 expects — the per-line prices and totals, the
         * three repriced totals, the three signed differences and the blocked ids.
         *
         * @param row            the row's identity, so a failed assertion names RP-1 rather than a payload
         * @param handover       the accepted payload the basket composed
         * @param reads          one answer per offer the catalogue answered about
         * @param method         the method the customer chose, absent while none is chosen
         * @param currentPrices  the expected {@code currentPrice} of every line, in handover order
         * @param lineTotals     the expected {@code lineTotal} of every line
         * @param states         the expected state of every line
         * @param productValue   the expected {@code repricedTotals.productValue}
         * @param delivery       the expected {@code repricedTotals.delivery}
         * @param total          the expected {@code repricedTotals.totalWithDelivery}
         * @param difference     the three expected differences, direction and amount
         * @param blocked        the expected blocked offer ids
         */
        record Row(
                String row,
                Handover handover,
                List<OfferAnswer> reads,
                DeliveryMethod method,
                List<Long> currentPrices,
                List<Long> lineTotals,
                List<RepricedLine.State> states,
                long productValue,
                long delivery,
                long total,
                Difference difference,
                List<String> blocked) {

            Repricing answer() {
                return CheckoutRepricing.reprice(handover, reads, method);
            }

            @Override
            public String toString() {
                return row;
            }
        }
    }
}
