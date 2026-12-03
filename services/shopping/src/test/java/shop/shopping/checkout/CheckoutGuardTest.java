package shop.shopping.checkout;

import java.lang.reflect.RecordComponent;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import shop.shopping.customer.Address;
import shop.shopping.customer.Recipient;
import shop.shopping.delivery.DeliveryChoice;
import shop.shopping.delivery.MethodVerdict;
import shop.shopping.delivery.MethodVerdicts;
import shop.shopping.money.Money;
import shop.shopping.money.MoneyFixture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Element 10 as a table (G1–G16): every row states one checkout state and asserts the whole verdict — whether it is allowed, the
 * exact ordered {@code reasons[]} and the exact {@code missing[]} — so a row proves the condition, its order in the wire list and
 * the component paths beside it (D27, D37, D50).
 *
 * <p>The rows are the spec's own: G1 the complete checkout, G2 the delivery not chosen with C2 not applicable, G3 the invoice branch
 * adding requirements without moving the price, G4 an infeasible method, G5/G6 the recipient absent and incomplete behind one code,
 * G7 the invoice missing both company fields, G8 the consumer order, G9/G10 a line without details and a line no longer for sale,
 * G11 a {@code stale} line whose read answered and therefore blocks nothing, G12/G13 every applicable condition reported once each
 * in wire order, G14 an allowed verdict answered twice, G15 the page order differing from the evaluation order and G16 an allowed
 * state that carries no payment confirmation anywhere.
 *
 * <p>The rows outside the table pin what a row cannot: determinism with the state unchanged (G14, D27), the other {@code stale}
 * branch — a failed read leaves no identifiers, so C5 refuses (element 08 B-2/RULE-3) — C2 failing closed when element 09's list names
 * no verdict for the choice, the absence of any payment field on the state and of any total on the verdict (G16), the wire spelling
 * and order of the five codes, and the two shapes a verdict refuses to be built in (element 10 rule 1, §Reason codes).
 */
class CheckoutGuardTest {

    @ParameterizedTest(name = "{0}")
    @MethodSource("theRows")
    void answersTheVerdictTheRowStates(CheckoutGuardFixture.Row table) {
        GuardVerdict verdict = CheckoutGuard.decide(table.state());

        assertThat(verdict.allowed()).isEqualTo(table.allowed());
        assertThat(verdict.reasons()).containsExactlyElementsOf(table.reasons());
        assertThat(verdict.missing()).containsExactlyElementsOf(table.missing());
    }

    @Test
    void answersTheSameVerdictTwiceAndLeavesTheStateUnchanged() {
        GuardState state = CheckoutGuardFixture.anIncompleteState();

        GuardVerdict first = CheckoutGuard.decide(state);
        GuardVerdict second = CheckoutGuard.decide(state);

        assertThat(second).isEqualTo(first);
        assertThat(state).isEqualTo(CheckoutGuardFixture.anIncompleteState());
        assertThat(first.reasons()).containsExactly(GuardReason.DELIVERY_NOT_CHOSEN, GuardReason.RECIPIENT_MISSING,
                GuardReason.INVOICING_DATA_INCOMPLETE);
        assertThat(CheckoutGuard.decide(CheckoutGuardFixture.aCompleteState()))
                .isEqualTo(CheckoutGuard.decide(CheckoutGuardFixture.aCompleteState()));
    }

    @Test
    void refusesAStaleLineTheReadLeftWithoutItsDetails() {
        GuardState state = CheckoutGuardFixture.aStateOf(CheckoutGuardFixture.aLineStaleWithoutItsDetails());

        assertThat(CheckoutGuard.decide(state).reasons()).containsExactly(GuardReason.OFFER_DETAILS_MISSING);
        assertThat(CheckoutGuard.decide(state).missing()).isEmpty();
    }

    @Test
    void acceptsACompanyNameAndATaxIdBesideTheInvoiceFlagOff() {
        GuardVerdict verdict = CheckoutGuard.decide(CheckoutGuardFixture.aStateWithFieldsTheFlagIgnores());

        assertThat(verdict.allowed()).isTrue();
        assertThat(verdict.missing()).isEmpty();
    }

    @Test
    void judgesNoMethodWhenNoneIsChosen() {
        GuardVerdict verdict = CheckoutGuard.decide(CheckoutGuardFixture.aStateOfNoChoiceWithoutAVerdict());

        assertThat(verdict.reasons()).containsExactly(GuardReason.DELIVERY_NOT_CHOSEN);
        assertThat(verdict.missing()).isEmpty();
    }

    @Test
    void namesTheAddressAndTheNameAsTheirOwnNestedPayloadPaths() {
        assertThat(CheckoutGuard.decide(CheckoutGuardFixture.aStateWhoseRecipientLacksTheName()).missing())
                .containsExactly("recipient.name");
        assertThat(CheckoutGuard.decide(CheckoutGuardFixture.aStateWhoseRecipientLacksTheStreet()).missing())
                .containsExactly("recipient.address.street");
        assertThat(CheckoutGuard.decide(CheckoutGuardFixture.aStateWhoseRecipientLacksTheCity()).missing())
                .containsExactly("recipient.address.city");
        assertThat(CheckoutGuard.decide(CheckoutGuardFixture.aStateWhoseRecipientLacksThePostalCode()).missing())
                .containsExactly("recipient.address.postalCode");
        assertThat(CheckoutGuard.decide(CheckoutGuardFixture.aStateWhoseRecipientLacksTheCountry()).missing())
                .containsExactly("recipient.address.country");
    }

    @Test
    void namesTwoBlankRecipientComponentsInThePayloadsFieldOrder() {
        GuardVerdict verdict = CheckoutGuard.decide(CheckoutGuardFixture.aStateWhoseRecipientLacksTheNameAndPostalCode());

        assertThat(verdict.missing()).containsExactly("recipient.name", "recipient.address.postalCode");
        assertThat(verdict.reasons()).containsExactly(GuardReason.RECIPIENT_MISSING);
    }

    @Test
    void namesTheInvoiceFieldThatIsBlankAndNotTheOneThatIsGiven() {
        assertThat(CheckoutGuard.decide(CheckoutGuardFixture.aStateInvoicedWithoutABuyerName()).missing())
                .containsExactly("invoice.buyerName");
        assertThat(CheckoutGuard.decide(CheckoutGuardFixture.aStateInvoicedWithoutANip()).missing())
                .containsExactly("invoice.nip");
    }

    @Test
    void refusesAChoiceNoVerdictAnswersFor() {
        GuardState state = CheckoutGuardFixture.aStateWithoutAVerdictForTheOneBox();

        assertThat(CheckoutGuard.decide(state).reasons()).containsExactly(GuardReason.DELIVERY_METHOD_NOT_FEASIBLE);
    }

    @Test
    void carriesNoPaymentFieldOnTheStateAndNoTotalOnTheVerdict() {
        assertThat(GuardState.class.getRecordComponents()).extracting(RecordComponent::getName)
                .containsExactly("lines", "delivery", "feasibility", "recipient", "invoicing");
        assertThat(GuardVerdict.class.getRecordComponents()).extracting(RecordComponent::getName)
                .containsExactly("allowed", "reasons", "missing");
        assertThat(CheckoutGuard.decide(CheckoutGuardFixture.aCompleteState()).allowed()).isTrue();
    }

    @Test
    void spellsTheReasonCodesInTheWireOrder() {
        assertThat(GuardReason.ALL).containsExactly("DELIVERY_NOT_CHOSEN", "DELIVERY_METHOD_NOT_FEASIBLE",
                "RECIPIENT_MISSING", "INVOICING_DATA_INCOMPLETE", "OFFER_DETAILS_MISSING");
    }

    @Test
    void refusesAVerdictTheWireCouldNotCarry() {
        assertThatThrownBy(() -> GuardVerdict.refused(List.of(), List.of()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> GuardVerdict.refused(
                List.of(GuardReason.RECIPIENT_MISSING, GuardReason.RECIPIENT_MISSING), List.of("recipient")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> GuardVerdict.refused(List.of("ORDER_INCOMPLETE"), List.of()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> GuardVerdict.refused(
                List.of(GuardReason.INVOICING_DATA_INCOMPLETE, GuardReason.RECIPIENT_MISSING),
                List.of("invoice.nip", "recipient")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> GuardVerdict.refused(List.of(GuardReason.RECIPIENT_MISSING), List.of()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> GuardVerdict.refused(List.of(GuardReason.DELIVERY_NOT_CHOSEN), List.of("recipient")))
                .isInstanceOf(IllegalArgumentException.class);
    }

    static Stream<CheckoutGuardFixture.Row> theRows() {
        return CheckoutGuardFixture.rows();
    }

    /**
     * The state of every row and the verdict it must answer, plus the builders a state is made of — all here because a state is
     * wider than two parameters ({@code test.new-needs-factory}).
     */
    public static final class CheckoutGuardFixture {

        static final String ONE_BOX = "ALLEGRO_ONE_BOX";

        static final String COURIER = "COURIER";

        static final String X_WING = "OF-1001";

        static final String FALCON = "OF-1002";

        static final String X_WING_NUMBER = "75423";

        static final String FALCON_NUMBER = "75375";

        static final String X_WING_NAME = "LEGO Star Wars X-Wing";

        static final String FALCON_NAME = "LEGO Sokół Millennium";

        static final String BUYER = "Bottega sp. z o.o.";

        static final String NIP = "8992740123";

        private static final String NAME = "Michał Michaluk";

        private static final String PHONE = "+48504773082";

        private static final String STREET = "Żwirki i Wigury 7/9";

        private static final String CITY = "Wrocław";

        private static final String POSTAL_CODE = "54-621";

        private static final String COUNTRY = "PL";

        private static final String SELLER = "UGREEN_POLSKA";

        private static final String PLN = MoneyFixture.PLN;

        private static final DeliveryChoice THE_ONE_BOX =
                new DeliveryChoice(ONE_BOX, anAmount(0), new DeliveryChoice.Location("POINT-WRO-001", null));

        private static final Address THE_ADDRESS = new Address(STREET, CITY, POSTAL_CODE, COUNTRY);

        private static final MethodVerdicts FEASIBLE = verdicts(MethodVerdict.feasible(ONE_BOX),
                MethodVerdict.feasible(COURIER));

        private static final MethodVerdicts CONTENT_NOT_ELIGIBLE = verdicts(
                MethodVerdict.excluded(ONE_BOX, MethodVerdict.CONTENT_NOT_ELIGIBLE), MethodVerdict.feasible(COURIER));

        private static final MethodVerdicts LOCATION_REQUIRED = verdicts(
                MethodVerdict.excluded(ONE_BOX, MethodVerdict.LOCATION_REQUIRED), MethodVerdict.feasible(COURIER));

        private static final MethodVerdicts COURIER_ONLY = verdicts(MethodVerdict.feasible(COURIER));

        private static final Recipient FULL = aRecipient(NAME, PHONE);

        private static final Recipient NO_PHONE = aRecipient(NAME, "");

        private static final GuardState.Invoicing OFF = new GuardState.Invoicing(false, null, null);

        private static final GuardState.Invoicing FIELDS_WITHOUT_A_DOCUMENT =
                new GuardState.Invoicing(false, BUYER, NIP);

        private static final GuardState.Invoicing NO_NIP = new GuardState.Invoicing(true, null, null);

        private static final GuardState.Invoicing INVOICED = new GuardState.Invoicing(true, BUYER, NIP);

        private static final GuardState.Invoicing NO_BUYER_NAME = new GuardState.Invoicing(true, null, NIP);

        private static final GuardState.Invoicing BLANK_NIP = new GuardState.Invoicing(true, BUYER, "");

        private CheckoutGuardFixture() {
        }

        static Stream<Row> rows() {
            List<RepricedLine> ok = twoLines();
            List<RepricedLine> noName = aLineWithoutAName();
            List<RepricedLine> gone = aLineNoLongerForSale();
            List<RepricedLine> stale = aLineStaleWithItsDetails();

            return Stream.of(
                    new Row("G1 lines ok, ONE_BOX feasible, full recipient, invoicing off",
                            new GuardState(ok, THE_ONE_BOX, FEASIBLE, FULL, OFF), true, List.of(), List.of()),
                    new Row("G2 lines ok, no delivery chosen, so C2 is not evaluated",
                            new GuardState(ok, null, FEASIBLE, FULL, OFF), false,
                            List.of(GuardReason.DELIVERY_NOT_CHOSEN), List.of()),
                    new Row("G3 lines ok, ONE_BOX feasible, full recipient, invoiced",
                            new GuardState(ok, THE_ONE_BOX, FEASIBLE, FULL, INVOICED), true, List.of(), List.of()),
                    new Row("G4 ONE_BOX infeasible for this content",
                            new GuardState(ok, THE_ONE_BOX, CONTENT_NOT_ELIGIBLE, FULL, OFF), false,
                            List.of(GuardReason.DELIVERY_METHOD_NOT_FEASIBLE), List.of()),
                    new Row("G5 no recipient saved",
                            new GuardState(ok, THE_ONE_BOX, FEASIBLE, null, OFF), false,
                            List.of(GuardReason.RECIPIENT_MISSING), List.of("recipient")),
                    new Row("G6 recipient without its phone",
                            new GuardState(ok, THE_ONE_BOX, FEASIBLE, NO_PHONE, OFF), false,
                            List.of(GuardReason.RECIPIENT_MISSING), List.of("recipient.phone")),
                    new Row("G7 invoiced without a buyer name and a nip",
                            new GuardState(ok, THE_ONE_BOX, FEASIBLE, FULL, NO_NIP), false,
                            List.of(GuardReason.INVOICING_DATA_INCOMPLETE),
                            List.of("invoice.buyerName", "invoice.nip")),
                    new Row("G8 consumer order — no invoice wanted, so its fields are not required",
                            new GuardState(ok, THE_ONE_BOX, FEASIBLE, FULL, OFF), true, List.of(), List.of()),
                    new Row("G9 one line without its name",
                            new GuardState(noName, THE_ONE_BOX, FEASIBLE, FULL, OFF), false,
                            List.of(GuardReason.OFFER_DETAILS_MISSING), List.of()),
                    new Row("G10 one line no longer for sale",
                            new GuardState(gone, THE_ONE_BOX, FEASIBLE, FULL, OFF), false,
                            List.of(GuardReason.OFFER_DETAILS_MISSING), List.of()),
                    new Row("G11 one stale line whose read answered",
                            new GuardState(stale, THE_ONE_BOX, FEASIBLE, FULL, OFF), true, List.of(), List.of()),
                    new Row("G12 one line without its name, no delivery, no recipient, no nip", new GuardState(noName,
                            null, FEASIBLE, null, NO_NIP), false,
                            List.of(GuardReason.DELIVERY_NOT_CHOSEN, GuardReason.RECIPIENT_MISSING,
                                    GuardReason.INVOICING_DATA_INCOMPLETE, GuardReason.OFFER_DETAILS_MISSING),
                            List.of("recipient", "invoice.buyerName", "invoice.nip")),
                    new Row("G13 no delivery, recipient without its phone, no nip",
                            new GuardState(ok, null, FEASIBLE, NO_PHONE, NO_NIP), false,
                            List.of(GuardReason.DELIVERY_NOT_CHOSEN, GuardReason.RECIPIENT_MISSING,
                                    GuardReason.INVOICING_DATA_INCOMPLETE),
                            List.of("recipient.phone", "invoice.buyerName", "invoice.nip")),
                    new Row("G14 the complete checkout — its repeat is the determinism test",
                            new GuardState(ok, THE_ONE_BOX, FEASIBLE, FULL, OFF), true, List.of(), List.of()),
                    new Row("G15 ONE_BOX missing its destination beside a line without its name",
                            new GuardState(noName, THE_ONE_BOX, LOCATION_REQUIRED, FULL, OFF), false,
                            List.of(GuardReason.DELIVERY_METHOD_NOT_FEASIBLE, GuardReason.OFFER_DETAILS_MISSING),
                            List.of()),
                    new Row("G16 the complete checkout, no payment confirmation anywhere",
                            new GuardState(ok, THE_ONE_BOX, FEASIBLE, FULL, OFF), true, List.of(), List.of()));
        }

        static GuardState aCompleteState() {
            return new GuardState(twoLines(), THE_ONE_BOX, FEASIBLE, FULL, OFF);
        }

        static GuardState anIncompleteState() {
            return new GuardState(twoLines(), null, FEASIBLE, NO_PHONE, NO_NIP);
        }

        static GuardState aStateWithFieldsTheFlagIgnores() {
            return new GuardState(twoLines(), THE_ONE_BOX, FEASIBLE, FULL, FIELDS_WITHOUT_A_DOCUMENT);
        }

        static GuardState aStateOf(List<RepricedLine> lines) {
            return new GuardState(lines, THE_ONE_BOX, FEASIBLE, FULL, OFF);
        }

        static GuardState aStateWithoutAVerdictForTheOneBox() {
            return new GuardState(twoLines(), THE_ONE_BOX, COURIER_ONLY, FULL, OFF);
        }

        static GuardState aStateOfNoChoiceWithoutAVerdict() {
            return new GuardState(twoLines(), null, COURIER_ONLY, FULL, OFF);
        }

        static GuardState aStateInvoicedWithoutABuyerName() {
            return new GuardState(twoLines(), THE_ONE_BOX, FEASIBLE, FULL, NO_BUYER_NAME);
        }

        static GuardState aStateInvoicedWithoutANip() {
            return new GuardState(twoLines(), THE_ONE_BOX, FEASIBLE, FULL, BLANK_NIP);
        }

        static GuardState aStateWhoseRecipientLacksTheName() {
            return aStateWhoseRecipientIs(aRecipient("", PHONE));
        }

        static GuardState aStateWhoseRecipientLacksTheStreet() {
            return aStateWhoseRecipientIs(aRecipient(NAME, PHONE, new Address("", CITY, POSTAL_CODE, COUNTRY)));
        }

        static GuardState aStateWhoseRecipientLacksTheCity() {
            return aStateWhoseRecipientIs(aRecipient(NAME, PHONE, new Address(STREET, " ", POSTAL_CODE, COUNTRY)));
        }

        static GuardState aStateWhoseRecipientLacksThePostalCode() {
            return aStateWhoseRecipientIs(aRecipient(NAME, PHONE, new Address(STREET, CITY, "", COUNTRY)));
        }

        static GuardState aStateWhoseRecipientLacksTheCountry() {
            return aStateWhoseRecipientIs(aRecipient(NAME, PHONE, new Address(STREET, CITY, POSTAL_CODE, " ")));
        }

        static GuardState aStateWhoseRecipientLacksTheNameAndPostalCode() {
            return aStateWhoseRecipientIs(aRecipient("", PHONE, new Address(STREET, CITY, "", COUNTRY)));
        }

        private static GuardState aStateWhoseRecipientIs(Recipient recipient) {
            return new GuardState(twoLines(), THE_ONE_BOX, FEASIBLE, recipient, OFF);
        }

        static List<RepricedLine> aLineStaleWithoutItsDetails() {
            return List.of(aLine(X_WING, X_WING_NUMBER, X_WING_NAME, RepricedLine.State.repriced),
                    aLine(FALCON, null, null, RepricedLine.State.stale));
        }

        private static List<RepricedLine> twoLines() {
            return List.of(aLine(X_WING, X_WING_NUMBER, X_WING_NAME, RepricedLine.State.repriced),
                    aLine(FALCON, FALCON_NUMBER, FALCON_NAME, RepricedLine.State.repriced));
        }

        private static List<RepricedLine> aLineWithoutAName() {
            return List.of(aLine(X_WING, X_WING_NUMBER, X_WING_NAME, RepricedLine.State.repriced),
                    aLine(FALCON, FALCON_NUMBER, null, RepricedLine.State.repriced));
        }

        private static List<RepricedLine> aLineNoLongerForSale() {
            return List.of(aLine(X_WING, X_WING_NUMBER, X_WING_NAME, RepricedLine.State.repriced),
                    aLine(FALCON, null, null, RepricedLine.State.unavailable));
        }

        private static List<RepricedLine> aLineStaleWithItsDetails() {
            return List.of(aLine(X_WING, X_WING_NUMBER, X_WING_NAME, RepricedLine.State.repriced),
                    aLine(FALCON, FALCON_NUMBER, FALCON_NAME, RepricedLine.State.stale));
        }

        private static RepricedLine aLine(String offerId, String productNumber, String name, RepricedLine.State state) {
            return new RepricedLine(offerId, productNumber, name, SELLER, 1, anAmount(99890), anAmount(99890),
                    new Money(0, PLN, Money.Kind.discount), anAmount(99890), state);
        }

        private static Recipient aRecipient(String name, String phone) {
            return aRecipient(name, phone, THE_ADDRESS);
        }

        private static Recipient aRecipient(String name, String phone, Address address) {
            return new Recipient(name, phone, address, notInvoiced());
        }

        private static Recipient.Invoicing notInvoiced() {
            return new Recipient.Invoicing(false, null, null);
        }

        private static MethodVerdicts verdicts(MethodVerdict... rows) {
            return new MethodVerdicts(List.of(rows));
        }

        private static Money anAmount(long amount) {
            return new Money(amount, PLN);
        }

        /**
         * One row of the table: the state the decision reads and the verdict element 10 expects — allowed or not, the ordered codes,
         * and the payload paths of the absent components.
         *
         * @param row     the row's identity, so a failed assertion names G13 rather than a payload
         * @param state   the lines, the choice, element 09's verdicts, the recipient and its invoice block
         * @param allowed whether every applicable condition is satisfied
         * @param reasons the expected {@code reasons[]}, in wire order
         * @param missing the expected {@code missing[]}, in element 11 §3's field order
         */
        record Row(
                String row,
                GuardState state,
                boolean allowed,
                List<String> reasons,
                List<String> missing) {

            @Override
            public String toString() {
                return row;
            }
        }
    }
}
