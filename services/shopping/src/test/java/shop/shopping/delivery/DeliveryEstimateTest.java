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

    @ParameterizedTest
    @MethodSource("theRowsOfAnInvalidConfiguration")
    void refusesAnInvalidConfigurationByName(DeliveryEstimateFixture.InvalidRow row) {
        assertThatThrownBy(row.document())
                .as("case #%d error %s", row.caseNumber(), row.error())
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageStartingWith(row.error());
    }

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

        public static Shipment theExampleShipment() {
            return new Shipment(NEAR_SHIPMENT, LocalDateTime.of(2026, 12, 2, 17, 40), WARSAW_WAREHOUSE, DPD, STANDARD,
                    DeliveryTimeConfigurationFixture.DOMESTIC, false,
                    List.of(new Shipment.Item(FIRST_OFFER, ItemAvailability.available)));
        }

        public static Shipment aShipmentConfirmedAt(LocalDateTime confirmAt) {
            return confirmedAt(theExampleShipment(), confirmAt);
        }

        public static Shipment aShipmentOfZone(String deliveryZone) {
            return inZone(theExampleShipment(), deliveryZone);
        }

        public static Shipment aShipmentOfService(String service) {
            return servedBy(theExampleShipment(), DPD, service);
        }

        public static Shipment theKrakowShipment() {
            Shipment krakow = servedBy(fromWarehouse(theExampleShipment(), KRAKOW_WAREHOUSE), INPOST, LOCKER);
            return confirmedAt(krakow, LocalDateTime.of(2026, 12, 3, 16, 0));
        }

        public static Shipment aShipmentThatIsCustomOrder() {
            Shipment example = theExampleShipment();
            return new Shipment(example.shipmentId(), example.confirmAt(), example.warehouse(), example.carrier(),
                    example.service(), example.deliveryZone(), true, example.items());
        }

        public static Shipment aShipmentWith(ItemAvailability availability) {
            return carrying(theExampleShipment(), List.of(new Shipment.Item(FIRST_OFFER, availability)));
        }

        public static Shipment aShipmentWithOneBlockedItem() {
            return carrying(theExampleShipment(), List.of(
                    new Shipment.Item(FIRST_OFFER, ItemAvailability.outOfStock),
                    new Shipment.Item(SECOND_OFFER, ItemAvailability.available)));
        }

        public static Shipment aShipmentWithTwoAvailableItems() {
            return carrying(theExampleShipment(), List.of(
                    new Shipment.Item(FIRST_OFFER, ItemAvailability.available),
                    new Shipment.Item(SECOND_OFFER, ItemAvailability.available)));
        }

        public static Shipment theFarShipmentOfTheSameBasket() {
            Shipment far = theExampleShipment();
            return inZone(new Shipment(FAR_SHIPMENT, far.confirmAt(), far.warehouse(), far.carrier(), far.service(),
                    far.deliveryZone(), far.customOrder(), far.items()), DeliveryTimeConfigurationFixture.REMOTE);
        }

        public static DeliveryTimeConfiguration aConfigurationWithACapOf(int workingDays) {
            DeliveryTimeConfiguration seeded = DeliveryTimeConfigurationFixture.theSeededConfiguration();
            return new DeliveryTimeConfiguration(seeded.version(), seeded.country(), seeded.timeZone(), seeded.granularity(),
                    seeded.quantile(), DeliveryTimeConfiguration.Cap.workingDays(workingDays), seeded.weekendDays(),
                    seeded.holidays(), seeded.defaultLane(), seeded.defaultDeliveryZone(), seeded.cutoffs(), seeded.transit());
        }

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

        public record DateRow(
                int caseNumber, Shipment shipment, LocalDate dispatchDay, int transitDays, String calendar, LocalDate etaDate) {
        }

        public record AbsenceRow(int caseNumber, Shipment shipment, EstimateReason reason) {
        }

        public record BlockedRow(
                int caseNumber, Shipment shipment, LocalDate etaDate, EstimateReason reason, List<BlockedItem> blockedItems) {

            public BlockedRow {
                blockedItems = List.copyOf(blockedItems);
            }
        }

        public record ShipmentRow(String shipmentId, Shipment shipment, LocalDate etaDate) {
        }

        public record PolicyRow(
                int caseNumber, DeliveryTimeConfiguration configuration, DeliveryTimeConfiguration.Cap configuredCap,
                LocalDate etaDate) {
        }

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
