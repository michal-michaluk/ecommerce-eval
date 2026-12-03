package shop.shopping.basket;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import shop.shopping.delivery.BlockedItem;
import shop.shopping.delivery.DeliveryTimeConfiguration;
import shop.shopping.delivery.DeliveryTimeConfigurationFixture;
import shop.shopping.delivery.DeliveryTimeConfigurationRead;
import shop.shopping.delivery.EstimateAnswer;
import shop.shopping.delivery.EstimateReason;
import shop.shopping.handover.ShipmentEstimate;
import shop.shopping.offer.OfferFulfilment;

import static org.assertj.core.api.Assertions.assertThat;
import static shop.shopping.basket.BasketFixture.ANKER;
import static shop.shopping.basket.BasketFixture.FIRST_OFFER;
import static shop.shopping.basket.BasketFixture.NOW;
import static shop.shopping.basket.BasketFixture.THIRD_OFFER;
import static shop.shopping.basket.BasketFixture.UGREEN;
import static shop.shopping.basket.BasketFixture.aFirstItem;
import static shop.shopping.basket.BasketFixture.aSecondItem;
import static shop.shopping.basket.BasketFixture.aThirdItemOfAnotherSeller;
import static shop.shopping.basket.BasketFixture.anOutOfStockItem;
import static shop.shopping.basket.BasketFixture.anUnavailableItem;
import static shop.shopping.basket.BasketFixture.aCatalog;
import static shop.shopping.basket.BasketFixture.anInertCatalog;

/**
 * Element 07 RULE-8 through the basket's own grouping: one answer per seller shipment, computed from the configuration instead of
 * configured, and never a maximum, a minimum or one date for the basket (D22, element 13 RULE-3).
 *
 * <p>The dates are element 07's own — dispatch day, the lane's working days, the projection walked — so a test states the answer it
 * expects with the calculation's factories and asserts the whole of it. The confirmation instant is either the probe's or the clock's,
 * and the configuration is the seeded one the provider answers ({@link DeliveryTimeConfigurationFixture}), so nothing here invents a
 * number: the shipment's warehouse is {@code WAW-1}, the configuration's default lane is {@code DPD × smart} with a {@code 18:00}
 * cut-off and one working day, and the destination zone is {@code PL-domestic}.
 */
class ShipmentEstimatesTest {

    private static final String STATED_CONFIRM_AT = "2026-12-02T17:40";

    private static final LocalDate STATED_DISPATCH_DAY = LocalDate.of(2026, 12, 2);

    private static final LocalDate STATED_ETA = LocalDate.of(2026, 12, 3);

    @Test
    void answersOneDatePerShipmentInTheOrderTheShipmentsAppear() {
        FixtureOfferCatalog offers = aCatalog();
        offers.sells(FIRST_OFFER, 5);
        offers.sells(THIRD_OFFER, 5);

        List<ShipmentEstimate> estimates = anEstimateHonouringTheProbe(offers)
                .of(List.of(aFirstItem(), aThirdItemOfAnotherSeller()), STATED_CONFIRM_AT);

        assertThat(estimates).containsExactly(
                ShipmentEstimate.of(UGREEN, aStatedDate()),
                ShipmentEstimate.of(ANKER, aStatedDate()));
    }

    @Test
    void keepsTheShipmentsOwnLineOutOfAnotherShipmentsAnswer() {
        FixtureOfferCatalog offers = aCatalog();
        offers.sells(FIRST_OFFER, 5);
        offers.sellsNamingNoWarehouse(THIRD_OFFER, 5);

        List<ShipmentEstimate> estimates = anEstimateHonouringTheProbe(offers)
                .of(List.of(aFirstItem(), aThirdItemOfAnotherSeller()), STATED_CONFIRM_AT);

        assertThat(estimates).containsExactly(
                ShipmentEstimate.of(UGREEN, aStatedDate()),
                ShipmentEstimate.of(ANKER, EstimateAnswer.refused(EstimateReason.NO_LEG_DATA, List.of(), 1)));
    }

    @Test
    void datesAShipmentByTheWarehouseItsFirstCountedRowNames() {
        FixtureOfferCatalog offers = aCatalog();
        offers.sellsFrom(FIRST_OFFER, new OfferFulfilment("KRK-1", false), 5);
        offers.sellsFrom(BasketFixture.SECOND_OFFER, new OfferFulfilment("WAW-1", false), 5);

        List<ShipmentEstimate> estimates = anEstimateHonouringTheProbe(offers)
                .of(List.of(aFirstItem(), aSecondItem()), STATED_CONFIRM_AT);

        assertThat(estimates).containsExactly(ShipmentEstimate.of(UGREEN,
                EstimateAnswer.refused(EstimateReason.NO_CUTOFF_CONFIGURED, List.of(), 1)));
    }

    @Test
    void answersNoLegDataWhenTheFirstCountedRowNamesNoWarehouseEvenIfALaterOneDoes() {
        FixtureOfferCatalog offers = aCatalog();
        offers.sellsNamingNoWarehouse(FIRST_OFFER, 5);
        offers.sells(BasketFixture.SECOND_OFFER, 5);

        List<ShipmentEstimate> estimates = anEstimateHonouringTheProbe(offers)
                .of(List.of(aFirstItem(), aSecondItem()), STATED_CONFIRM_AT);

        assertThat(estimates).containsExactly(
                ShipmentEstimate.of(UGREEN, EstimateAnswer.refused(EstimateReason.NO_LEG_DATA, List.of(), 1)));
    }

    @Test
    void namesTheReasonOfAShipmentWhoseDateCannotExistAndKeepsTheOthers() {
        FixtureOfferCatalog offers = aCatalog();
        offers.sells(FIRST_OFFER, 5);
        offers.sells(THIRD_OFFER, 0);

        List<ShipmentEstimate> estimates = anEstimateHonouringTheProbe(offers)
                .of(List.of(aFirstItem(), anOutOfStockItem()), STATED_CONFIRM_AT);

        assertThat(estimates).containsExactly(ShipmentEstimate.of(UGREEN,
                EstimateAnswer.refused(EstimateReason.OUT_OF_STOCK,
                        List.of(new BlockedItem(BasketFixture.SECOND_OFFER, EstimateReason.OUT_OF_STOCK)), 1)));
    }

    @Test
    void leavesAnUnavailableRowOutOfEveryShipmentBecauseItNeverCrosses() {
        FixtureOfferCatalog offers = aCatalog();
        offers.sells(FIRST_OFFER, 5);

        List<ShipmentEstimate> estimates = anEstimateHonouringTheProbe(offers)
                .of(List.of(aFirstItem(), anUnavailableItem()), STATED_CONFIRM_AT);

        assertThat(estimates).containsExactly(ShipmentEstimate.of(UGREEN, aStatedDate()));
        assertThat(ShipmentEstimates.shipmentsOf(List.of(aFirstItem(), anUnavailableItem())))
                .containsOnlyKeys(UGREEN);
    }

    @Test
    void carriesEveryBlockedLineOfTheShipmentWithItsOwnReason() {
        FixtureOfferCatalog offers = aCatalog();
        offers.sells(FIRST_OFFER, 5);
        offers.sells(BasketFixture.SECOND_OFFER, 0);

        List<ShipmentEstimate> estimates = anEstimateHonouringTheProbe(offers)
                .of(List.of(aFirstItem(), aSecondItem(), anOutOfStockItem()), STATED_CONFIRM_AT);

        assertThat(estimates).containsExactly(ShipmentEstimate.of(UGREEN, EstimateAnswer.refused(
                EstimateReason.OUT_OF_STOCK,
                List.of(new BlockedItem(BasketFixture.SECOND_OFFER, EstimateReason.OUT_OF_STOCK)), 1)));
    }

    @Test
    void statesNoLegDataForEveryShipmentOfACountryNobodyConfigured() {
        FixtureOfferCatalog offers = aCatalog();
        offers.sells(FIRST_OFFER, 5);

        List<ShipmentEstimate> estimates = anEstimateWithoutConfiguration(offers)
                .of(List.of(aFirstItem(), aThirdItemOfAnotherSeller()), STATED_CONFIRM_AT);

        assertThat(estimates).containsExactly(
                ShipmentEstimate.of(UGREEN, EstimateAnswer.refused(EstimateReason.NO_LEG_DATA, List.of(), 0)),
                ShipmentEstimate.of(ANKER, EstimateAnswer.refused(EstimateReason.NO_LEG_DATA, List.of(), 0)));
    }

    @Test
    void statesCustomOrderForAShipmentThatWalksNoLane() {
        FixtureOfferCatalog offers = aCatalog();
        offers.sellsFrom(FIRST_OFFER, new OfferFulfilment(FixtureOfferCatalog.SHIPS_FROM.warehouse(), true), 5);

        List<ShipmentEstimate> estimates = anEstimateHonouringTheProbe(offers)
                .of(List.of(aFirstItem()), STATED_CONFIRM_AT);

        assertThat(estimates).containsExactly(
                ShipmentEstimate.of(UGREEN, EstimateAnswer.refused(EstimateReason.CUSTOM_ORDER, List.of(), 1)));
    }

    @Test
    void readsTheStatedInstantOnlyWhileTheDeploymentHonoursTheProbe() {
        FixtureOfferCatalog offers = aCatalog();
        offers.sells(FIRST_OFFER, 5);
        List<BasketItem> oneShipment = List.of(aFirstItem());

        assertThat(anEstimateHonouringTheProbe(offers).of(oneShipment, STATED_CONFIRM_AT))
                .containsExactly(ShipmentEstimate.of(UGREEN, aStatedDate()));
        assertThat(anEstimateIgnoringTheProbe(offers).of(oneShipment, STATED_CONFIRM_AT))
                .containsExactly(ShipmentEstimate.of(UGREEN,
                        EstimateAnswer.dated(LocalDate.of(2026, 11, 26), 1, "PL-2026w47",
                                LocalDate.of(2026, 11, 27), 1)));
    }

    @Test
    void answersNothingForABasketWithNoCountedRow() {
        DeliveryTimeConfigurationRead readEveryTime = country -> {
            throw new AssertionError("an empty basket asks no configuration");
        };
        ShipmentEstimates estimates = BasketEstimateFixture.anEstimateFromRead(readEveryTime, anInertCatalog(), NOW,
                true);

        assertThat(estimates.of(List.of(aFirstItem().withSelection(false)), STATED_CONFIRM_AT)).isEmpty();
        assertThat(estimates.of(List.of(), STATED_CONFIRM_AT)).isEmpty();
    }

    @Test
    void groupsTheCountedRowsOfOneSellerIntoTheShipmentItAnswers() {
        FixtureOfferCatalog offers = aCatalog();
        offers.sells(FIRST_OFFER, 5);
        offers.sells(BasketFixture.SECOND_OFFER, 5);

        assertThat(ShipmentEstimates.shipmentsOf(List.of(aFirstItem(), aSecondItem(),
                aThirdItemOfAnotherSeller().withSelection(false))))
                .hasSize(1)
                .containsOnlyKeys(UGREEN);
    }

    private static EstimateAnswer aStatedDate() {
        return EstimateAnswer.dated(STATED_DISPATCH_DAY, 1, "PL-2026w48", STATED_ETA, 1);
    }

    private static ShipmentEstimates anEstimateHonouringTheProbe(OfferCatalog offers) {
        return BasketEstimateFixture.anEstimateOf(theSeededConfiguration(), offers, NOW, true);
    }

    private static ShipmentEstimates anEstimateIgnoringTheProbe(OfferCatalog offers) {
        return BasketEstimateFixture.anEstimateOf(theSeededConfiguration(), offers, NOW, false);
    }

    private static ShipmentEstimates anEstimateWithoutConfiguration(OfferCatalog offers) {
        return BasketEstimateFixture.anEstimateWithoutConfiguration(offers, NOW);
    }



    private static DeliveryTimeConfiguration theSeededConfiguration() {
        return DeliveryTimeConfigurationFixture.theSeededConfiguration();
    }
}
