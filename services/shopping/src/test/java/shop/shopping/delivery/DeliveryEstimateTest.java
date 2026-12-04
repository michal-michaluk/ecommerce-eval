package shop.shopping.delivery;

import java.lang.reflect.RecordComponent;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Stream;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import shop.shopping.offer.ItemAvailability;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Element 07 as the table {@code prototypes/delivery-estimate.prove.md} states it: the document's four examples and six families,
 * <strong>20 cases, one row here for one case there</strong>, and every row asserts every column of its family's expected table.
 *
 * <p>The six families are the six things the document proves: a date derived from the cut-off, the dispatch day and the lane
 * (#1–#6, dispatch day, transit days, calendar, eta date and reason); no date without a named reason (#7–#11, eta date and reason);
 * the blocked line named while the other lines keep their own status (#12–#13, eta date, reason and blocked items); two shipments
 * answered independently (#14–#15, shipment id, eta date and — asserted as the absence of any such field — the aggregate);
 * the quantile and the cap carried and never applied (#16–#17, the configuration's own quantile and cap, the cap applied, eta date and
 * reason); and a broken configuration refused by name (#18–#20, config state and error — an {@code invalid} document where it is built,
 * two whole documents of different versions where they are joined).
 *
 * <p>The configuration is the seeded one of {@code leg-data.prove.md} — {@code version: 1}, {@code Europe/Warsaw}, {@code p50},
 * {@code cap: none}, the three cut-offs {@code 17:50}/{@code 18:00}/{@code 15:00}, the four lane rows and the four holidays — built by
 * {@link DeliveryTimeConfigurationFixture}, so a row states a case in business terms and never a twelve-argument construction.
 *
 * <p>The rows outside the table pin what a row cannot: that the answer records the version it was computed under (RULE-5) and that a
 * date is refused beside a reason (RULE-6).
 */
class DeliveryEstimateTest {

    @ParameterizedTest
    @MethodSource("theRowsThatDeriveADate")
    void derivesTheDateFromTheCutoffTheDispatchDayAndTheLane(DeliveryEstimateFixture.DateRow row) {
        EstimateAnswer answer = theAnswerFor(row.shipment());

        assertThat(answer.dispatchDay()).as("case #%d dispatch_day", row.caseNumber()).isEqualTo(row.dispatchDay());
        assertThat(answer.transitDays()).as("case #%d transit_days", row.caseNumber()).isEqualTo(row.transitDays());
        assertThat(answer.calendar()).as("case #%d calendar", row.caseNumber()).isEqualTo(row.calendar());
        assertThat(answer.etaDate()).as("case #%d eta_date", row.caseNumber()).isEqualTo(row.etaDate());
        assertThat(answer.reason()).as("case #%d reason", row.caseNumber()).isNull();
    }

    @ParameterizedTest
    @MethodSource("theRowsThatStopTheCalculation")
    void answersNoDateWithANamedReason(DeliveryEstimateFixture.AbsenceRow row) {
        EstimateAnswer answer = theAnswerFor(row.shipment());

        assertThat(answer.etaDate()).as("case #%d eta_date", row.caseNumber()).isNull();
        assertThat(answer.reason()).as("case #%d reason", row.caseNumber()).isEqualTo(row.reason());
    }

    @ParameterizedTest
    @MethodSource("theRowsOfAMixedShipment")
    void namesTheBlockedLineAndKeepsEveryOtherLineItsOwnStatus(DeliveryEstimateFixture.BlockedRow row) {
        EstimateAnswer answer = theAnswerFor(row.shipment());

        assertThat(answer.etaDate()).as("case #%d eta_date", row.caseNumber()).isEqualTo(row.etaDate());
        assertThat(answer.reason()).as("case #%d reason", row.caseNumber()).isEqualTo(row.reason());
        assertThat(answer.blockedItems()).as("case #%d blocked_items", row.caseNumber())
                .containsExactlyElementsOf(row.blockedItems());
    }

    @ParameterizedTest
    @MethodSource("theRowsOfTwoShipments")
    void answersTwoShipmentsOfOneBasketIndependently(DeliveryEstimateFixture.ShipmentRow row) {
        EstimateAnswer answer = theAnswerFor(row.shipment());

        assertThat(answer.etaDate()).as("shipment %s eta_date", row.shipmentId()).isEqualTo(row.etaDate());
        assertThat(componentNames()).as("shipment %s aggregate", row.shipmentId()).doesNotContain("aggregate");
    }

    @ParameterizedTest
    @MethodSource("theRowsOfTheQuantileAndTheCap")
    void statesThatNoCapWasAppliedAndLeavesTheDateAlone(DeliveryEstimateFixture.PolicyRow row) {
        EstimateAnswer answer = new DeliveryEstimate(row.configuration())
                .calculate(DeliveryEstimateFixture.theExampleShipment());

        assertThat(row.configuration().quantile()).as("case #%d quantile", row.caseNumber()).isEqualTo(50);
        assertThat(row.configuration().cap()).as("case #%d configured cap", row.caseNumber())
                .isEqualTo(row.configuredCap());
        assertThat(answer.capApplied()).as("case #%d cap_applied", row.caseNumber())
                .isEqualTo(DeliveryTimeConfiguration.Cap.none());
        assertThat(answer.etaDate()).as("case #%d eta_date", row.caseNumber()).isEqualTo(row.etaDate());
        assertThat(answer.reason()).as("case #%d reason", row.caseNumber()).isNull();
    }

    /**
     * Family #1 and #2 of {@code a broken configuration is refused, not silently repaired}: {@code config_state: invalid}, and the
     * document is refused where it is built — a broken configuration never becomes a value an estimate could read, so no answer
     * exists to be repaired and none is reached.
     */
    @ParameterizedTest
    @MethodSource("theRowsOfAnInvalidConfiguration")
    void refusesAnInvalidConfigurationByName(DeliveryEstimateFixture.InvalidRow row) {
        assertThatThrownBy(row.document())
                .as("case #%d error %s", row.caseNumber(), row.error())
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageStartingWith(row.error());
    }

    /**
     * Family #3: {@code config_state: mixed_versions} and {@code error: MIXED_VERSIONS} — the state is not a broken document but
     * two whole ones of different versions, so each is read on its own and only their join is refused (element 08 RULE-5).
     */
    @Test
    void refusesTwoWholeDocumentsOfDifferentVersionsInOneAnswer() {
        DeliveryTimeConfiguration seeded = DeliveryTimeConfigurationFixture.theSeededConfiguration();
        DeliveryTimeConfiguration changed = DeliveryTimeConfigurationFixture.aConfigurationOfVersion(2);

        assertThatThrownBy(() -> DeliveryTimeConfiguration.agreedVersion(List.of(seeded, changed)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageStartingWith("MIXED_VERSIONS");
        assertThat(DeliveryTimeConfiguration.agreedVersion(List.of(seeded))).isEqualTo(seeded.version());
        assertThat(DeliveryTimeConfiguration.agreedVersion(List.of(changed))).isEqualTo(changed.version());
    }

    @Test
    void recordsTheConfigurationVersionItWasComputedUnder() {
        assertThat(theAnswerFor(DeliveryEstimateFixture.theExampleShipment()).version())
                .isEqualTo(DeliveryTimeConfigurationFixture.VERSION);
    }

    @Test
    void refusesAnAnswerThatStatesADateBesideAReason() {
        assertThatThrownBy(DeliveryEstimateFixture::anAnswerThatStatesADateBesideAReason)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("a refusal carries no stage");
    }

    static Stream<DeliveryEstimateFixture.DateRow> theRowsThatDeriveADate() {
        return DeliveryEstimateFixture.theRowsThatDeriveADate();
    }

    static Stream<DeliveryEstimateFixture.AbsenceRow> theRowsThatStopTheCalculation() {
        return DeliveryEstimateFixture.theRowsThatStopTheCalculation();
    }

    static Stream<DeliveryEstimateFixture.BlockedRow> theRowsOfAMixedShipment() {
        return DeliveryEstimateFixture.theRowsOfAMixedShipment();
    }

    static Stream<DeliveryEstimateFixture.ShipmentRow> theRowsOfTwoShipments() {
        return DeliveryEstimateFixture.theRowsOfTwoShipments();
    }

    static Stream<DeliveryEstimateFixture.PolicyRow> theRowsOfTheQuantileAndTheCap() {
        return DeliveryEstimateFixture.theRowsOfTheQuantileAndTheCap();
    }

    static Stream<DeliveryEstimateFixture.InvalidRow> theRowsOfAnInvalidConfiguration() {
        return DeliveryEstimateFixture.theRowsOfAnInvalidConfiguration();
    }

    private static EstimateAnswer theAnswerFor(Shipment shipment) {
        return new DeliveryEstimate(DeliveryTimeConfigurationFixture.theSeededConfiguration()).calculate(shipment);
    }

    private static List<String> componentNames() {
        return Stream.of(EstimateAnswer.class.getRecordComponents()).map(RecordComponent::getName).toList();
    }

    /**
     * The 20 cases of the prove document as rows, one factory per shipment shape a case needs — the whole table lives here because a
     * shipment is wider than two parameters ({@code test.new-needs-factory}).
     *
     * <p>Provenance: the example shipment is the document's own ({@code S-1}, {@code 2026-12-02T17:40}, {@code WAW-1}, {@code DPD},
     * {@code standard}, {@code PL-domestic}, not made to order, one available line), and the deviations are the cases' own — a confirm
     * instant, a zone, a service, the Kraków warehouse with its {@code 15:00} cut-off, a flagged order, a mixed item list, the far
     * shipment of the same basket. The two configurations cover the policy rows: the seeded one and the same configuration carrying a
     * horizon cap of ten working days.
     */
    public static final class DeliveryEstimateFixture {

        public static final String NEAR_SHIPMENT = "S-1";

        public static final String FAR_SHIPMENT = "S-2";

        public static final String FIRST_OFFER = "17215270927";

        public static final String SECOND_OFFER = "15817326864";

        public static final String NO_LANE = "EU-other";

        public static final String NO_CUTOFF_SERVICE = "express";

        private static final String WARSAW_WAREHOUSE = "WAW-1";

        private static final String KRAKOW_WAREHOUSE = "KRK-1";

        private static final String DPD = "DPD";

        private static final String INPOST = "INPOST";

        private static final String STANDARD = "standard";

        private static final String LOCKER = "locker";

        private DeliveryEstimateFixture() {
        }

        /**
         * Case #1 of the promise family and the document's example shipment: confirmed at {@code 17:40}, ten minutes before the
         * {@code WAW-1 × DPD × standard} cut-off of {@code 17:50}.
         */
        public static Shipment theExampleShipment() {
            return new Shipment(NEAR_SHIPMENT, LocalDateTime.of(2026, 12, 2, 17, 40), WARSAW_WAREHOUSE, DPD, STANDARD,
                    DeliveryTimeConfigurationFixture.DOMESTIC, false,
                    List.of(new Shipment.Item(FIRST_OFFER, ItemAvailability.available)));
        }

        /** Cases #2–#4 of the promise family: the same shipment confirmed at another instant. */
        public static Shipment aShipmentConfirmedAt(LocalDateTime confirmAt) {
            return confirmedAt(theExampleShipment(), confirmAt);
        }

        /** Case #5: the far lane of the same carrier and service, two working days instead of one. */
        public static Shipment aShipmentOfZone(String deliveryZone) {
            return inZone(theExampleShipment(), deliveryZone);
        }

        /** Case #5 of the named answers: a service no cut-off is configured for. */
        public static Shipment aShipmentOfService(String service) {
            return servedBy(theExampleShipment(), DPD, service);
        }

        /** Case #6: a {@code 15:00} cut-off missed by an hour, on a two-day locker lane. */
        public static Shipment theKrakowShipment() {
            Shipment krakow = servedBy(fromWarehouse(theExampleShipment(), KRAKOW_WAREHOUSE), INPOST, LOCKER);
            return confirmedAt(krakow, LocalDateTime.of(2026, 12, 3, 16, 0));
        }

        /** Case #3 of the named answers: made to order, so no lane's transit applies. */
        public static Shipment aShipmentThatIsCustomOrder() {
            Shipment example = theExampleShipment();
            return new Shipment(example.shipmentId(), example.confirmAt(), example.warehouse(), example.carrier(),
                    example.service(), example.deliveryZone(), true, example.items());
        }

        /** Cases #1 and #2 of the named answers: one line, in the state the case names. */
        public static Shipment aShipmentWith(ItemAvailability availability) {
            return carrying(theExampleShipment(), List.of(new Shipment.Item(FIRST_OFFER, availability)));
        }

        /** Case #1 of the blocked line: one blocked line and one sellable line in the same shipment. */
        public static Shipment aShipmentWithOneBlockedItem() {
            return carrying(theExampleShipment(), List.of(
                    new Shipment.Item(FIRST_OFFER, ItemAvailability.outOfStock),
                    new Shipment.Item(SECOND_OFFER, ItemAvailability.available)));
        }

        /** Case #2 of the blocked line: two lines, neither blocked. */
        public static Shipment aShipmentWithTwoAvailableItems() {
            return carrying(theExampleShipment(), List.of(
                    new Shipment.Item(FIRST_OFFER, ItemAvailability.available),
                    new Shipment.Item(SECOND_OFFER, ItemAvailability.available)));
        }

        /** Case #2 of the two shipments: the far lane of the same basket. */
        public static Shipment theFarShipmentOfTheSameBasket() {
            Shipment far = theExampleShipment();
            return inZone(new Shipment(FAR_SHIPMENT, far.confirmAt(), far.warehouse(), far.carrier(), far.service(),
                    far.deliveryZone(), far.customOrder(), far.items()), DeliveryTimeConfigurationFixture.REMOTE);
        }

        /** Cases #1 and #2 of the quantile and the cap: the shipped configuration and the same one carrying a ten-day cap. */
        public static DeliveryTimeConfiguration aConfigurationWithACapOf(int workingDays) {
            DeliveryTimeConfiguration seeded = DeliveryTimeConfigurationFixture.theSeededConfiguration();
            return new DeliveryTimeConfiguration(seeded.version(), seeded.country(), seeded.timeZone(), seeded.granularity(),
                    seeded.quantile(), DeliveryTimeConfiguration.Cap.workingDays(workingDays), seeded.weekendDays(),
                    seeded.holidays(), seeded.defaultLane(), seeded.defaultDeliveryZone(), seeded.cutoffs(), seeded.transit());
        }

        /** The answer RULE-6 forbids: a date stated beside the reason that says there is none. */
        public static EstimateAnswer anAnswerThatStatesADateBesideAReason() {
            return new EstimateAnswer(LocalDate.of(2026, 12, 3), LocalDate.of(2026, 12, 2), 1, "PL-2026w48",
                    EstimateReason.OUT_OF_STOCK, List.of(), DeliveryTimeConfiguration.Cap.none(),
                    DeliveryTimeConfigurationFixture.VERSION);
        }

        static Stream<DateRow> theRowsThatDeriveADate() {
            return Stream.of(
                    new DateRow(1, theExampleShipment(), LocalDate.of(2026, 12, 2), 1, "PL-2026w48", LocalDate.of(2026, 12, 3)),
                    new DateRow(2, aShipmentConfirmedAt(LocalDateTime.of(2026, 12, 2, 18, 10)), LocalDate.of(2026, 12, 3), 1,
                            "PL-2026w48", LocalDate.of(2026, 12, 4)),
                    new DateRow(3, aShipmentConfirmedAt(LocalDateTime.of(2026, 12, 5, 10, 0)), LocalDate.of(2026, 12, 7), 1,
                            "PL-2026w49", LocalDate.of(2026, 12, 8)),
                    new DateRow(4, aShipmentConfirmedAt(LocalDateTime.of(2026, 12, 24, 10, 0)), LocalDate.of(2026, 12, 28), 1,
                            "PL-2026w52", LocalDate.of(2026, 12, 29)),
                    new DateRow(5, aShipmentOfZone(DeliveryTimeConfigurationFixture.REMOTE), LocalDate.of(2026, 12, 2), 2,
                            "PL-2026w48", LocalDate.of(2026, 12, 4)),
                    new DateRow(6, theKrakowShipment(), LocalDate.of(2026, 12, 4), 2, "PL-2026w48", LocalDate.of(2026, 12, 8)));
        }

        static Stream<AbsenceRow> theRowsThatStopTheCalculation() {
            return Stream.of(
                    new AbsenceRow(1, aShipmentWith(ItemAvailability.outOfStock), EstimateReason.OUT_OF_STOCK),
                    new AbsenceRow(2, aShipmentWith(ItemAvailability.unavailable), EstimateReason.UNAVAILABLE),
                    new AbsenceRow(3, aShipmentThatIsCustomOrder(), EstimateReason.CUSTOM_ORDER),
                    new AbsenceRow(4, aShipmentOfZone(NO_LANE), EstimateReason.NO_LEG_DATA),
                    new AbsenceRow(5, aShipmentOfService(NO_CUTOFF_SERVICE), EstimateReason.NO_CUTOFF_CONFIGURED));
        }

        static Stream<BlockedRow> theRowsOfAMixedShipment() {
            return Stream.of(
                    new BlockedRow(1, aShipmentWithOneBlockedItem(), null, EstimateReason.OUT_OF_STOCK,
                            List.of(new BlockedItem(FIRST_OFFER, EstimateReason.OUT_OF_STOCK))),
                    new BlockedRow(2, aShipmentWithTwoAvailableItems(), LocalDate.of(2026, 12, 3), null, List.of()));
        }

        static Stream<ShipmentRow> theRowsOfTwoShipments() {
            return Stream.of(
                    new ShipmentRow(NEAR_SHIPMENT, theExampleShipment(), LocalDate.of(2026, 12, 3)),
                    new ShipmentRow(FAR_SHIPMENT, theFarShipmentOfTheSameBasket(), LocalDate.of(2026, 12, 4)));
        }

        static Stream<PolicyRow> theRowsOfTheQuantileAndTheCap() {
            return Stream.of(
                    new PolicyRow(1, DeliveryTimeConfigurationFixture.theSeededConfiguration(),
                            DeliveryTimeConfiguration.Cap.none(), LocalDate.of(2026, 12, 3)),
                    new PolicyRow(2, aConfigurationWithACapOf(10), DeliveryTimeConfiguration.Cap.workingDays(10),
                            LocalDate.of(2026, 12, 3)));
        }

        static Stream<InvalidRow> theRowsOfAnInvalidConfiguration() {
            return Stream.of(
                    new InvalidRow(1, "DUPLICATE_LANE",
                            () -> DeliveryTimeConfigurationFixture.aConfigurationWithTransit(
                                    DeliveryTimeConfigurationFixture.theSameLaneTwice())),
                    new InvalidRow(2, "ROW_WITHOUT_SOURCE", DeliveryTimeConfigurationFixture::aLaneWithoutItsSource));
        }

        /** One row of `a date is derived from the cut-off, the dispatch day and the lane`: the stage and the day it produced. */
        public record DateRow(
                int caseNumber, Shipment shipment, LocalDate dispatchDay, int transitDays, String calendar, LocalDate etaDate) {
        }

        /** One row of `no date is a named answer`: the family's {@code eta_date} column is {@code null} on every row. */
        public record AbsenceRow(int caseNumber, Shipment shipment, EstimateReason reason) {
        }

        /** One row of `the shipment names the blocked line`: a date or a reason, and the lines that carried the reason. */
        public record BlockedRow(
                int caseNumber, Shipment shipment, LocalDate etaDate, EstimateReason reason, List<BlockedItem> blockedItems) {

            public BlockedRow {
                blockedItems = List.copyOf(blockedItems);
            }
        }

        /** One row of `two shipments are answered independently`: no aggregate column exists to compare them by. */
        public record ShipmentRow(String shipmentId, Shipment shipment, LocalDate etaDate) {
        }

        /** One row of `the policy's quantile and cap are applied, not assumed`: what the configuration states and the day it answers. */
        public record PolicyRow(
                int caseNumber, DeliveryTimeConfiguration configuration, DeliveryTimeConfiguration.Cap configuredCap,
                LocalDate etaDate) {
        }

        /** One row of `a broken configuration is refused, not silently repaired`: the document, and the fault it is refused with. */
        public record InvalidRow(int caseNumber, String error, ThrowingCallable document) {
        }

        private static Shipment confirmedAt(Shipment shipment, LocalDateTime confirmAt) {
            return new Shipment(shipment.shipmentId(), confirmAt, shipment.warehouse(), shipment.carrier(), shipment.service(),
                    shipment.deliveryZone(), shipment.customOrder(), shipment.items());
        }

        private static Shipment inZone(Shipment shipment, String deliveryZone) {
            return new Shipment(shipment.shipmentId(), shipment.confirmAt(), shipment.warehouse(), shipment.carrier(),
                    shipment.service(), deliveryZone, shipment.customOrder(), shipment.items());
        }

        private static Shipment servedBy(Shipment shipment, String carrier, String service) {
            return new Shipment(shipment.shipmentId(), shipment.confirmAt(), shipment.warehouse(), carrier, service,
                    shipment.deliveryZone(), shipment.customOrder(), shipment.items());
        }

        private static Shipment fromWarehouse(Shipment shipment, String warehouse) {
            return new Shipment(shipment.shipmentId(), shipment.confirmAt(), warehouse, shipment.carrier(), shipment.service(),
                    shipment.deliveryZone(), shipment.customOrder(), shipment.items());
        }

        private static Shipment carrying(Shipment shipment, List<Shipment.Item> items) {
            return new Shipment(shipment.shipmentId(), shipment.confirmAt(), shipment.warehouse(), shipment.carrier(),
                    shipment.service(), shipment.deliveryZone(), shipment.customOrder(), items);
        }
    }
}
