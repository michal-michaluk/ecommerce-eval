package shop.shopping.basket;

import org.junit.jupiter.api.Test;

import shop.shopping.JsonAssert;
import shop.shopping.customer.Channel;
import shop.shopping.delivery.DeliveryRates;

import static shop.shopping.basket.BasketFixture.FIRST_OFFER;
import static shop.shopping.basket.BasketFixture.SECOND_OFFER;
import static shop.shopping.basket.BasketFixture.THIRD_OFFER;
import static shop.shopping.basket.BasketFixture.aBasketWith;
import static shop.shopping.basket.BasketFixture.aCatalog;
import static shop.shopping.basket.BasketFixture.aFirstItem;
import static shop.shopping.basket.BasketFixture.aSecondItem;
import static shop.shopping.basket.BasketFixture.aSnapshotOf;
import static shop.shopping.basket.BasketFixture.aThirdItemOfAnotherSeller;
import static shop.shopping.basket.BasketFixture.anEmptyBasket;
import static shop.shopping.basket.BasketFixture.anOutOfStockItem;
import static shop.shopping.basket.BasketFixture.anUnavailableItem;

class BasketContentTest {

    private static final String A_DATE = """
            { "seller": "UGREEN_POLSKA", "eta_date": "2026-11-27", "dispatch_day": "2026-11-26", "transit_days": 1,
              "calendar": "PL-2026w47", "reason": null, "blocked_items": [] }""";

    private static final String STEP_TWELVE = """
            {
              "items": [
                { "offerId": "OF-1001", "selected": true, "lineTotal": { "amount": 99890 } },
                { "offerId": "OF-1002", "selected": false, "lineTotal": { "amount": 99890 } }
              ],
              "shipments": [ { "seller": "UGREEN_POLSKA", "items": ["OF-1001"] } ],
              "totals": {
                "productValue": { "amount": 99890 },
                "delivery": { "amount": 9990 },
                "totalWithDelivery": { "amount": 109880 }
              },
              "deliveryEstimates": [ %s ]
            }
            """.formatted(A_DATE);

    private static final String STEP_TWENTY = """
            {
              "items": [
                { "offerId": "OF-1001", "selected": true,
                  "availability": { "status": "available", "stale": false } },
                { "offerId": "OF-1002", "selected": false,
                  "availability": { "status": "outOfStock", "stale": false } },
                { "offerId": "OF-2007", "seller": "ANKER_STORE", "selected": true,
                  "availability": { "status": "unavailable", "stale": false } }
              ],
              "shipments": [ { "seller": "UGREEN_POLSKA", "items": ["OF-1001"] } ],
              "totals": {
                "productValue": { "amount": 99890 },
                "delivery": { "amount": 9990 },
                "totalWithDelivery": { "amount": 109880 }
              },
              "deliveryEstimates": [ %s ]
            }
            """.formatted(A_DATE);

    private static final String STEP_TWO = """

                {
                  "basketId": "B-7f3a",
                  "state": "active",
                  "currency": "PLN",
                  "items": [],
                  "shipments": [],
                  "totals": {
                    "productValue": { "amount": 0, "currency": "PLN", "kind": "charge" },
                    "discountValue": { "amount": 0, "currency": "PLN", "kind": "discount" },
                    "delivery": { "amount": 0, "currency": "PLN", "kind": "charge" },
                    "totalWithDelivery": { "amount": 0, "currency": "PLN", "kind": "charge" }
                  },
                  "deliveryEstimates": []
                }
                """;

    private static final String STEP_THREE = """

                {
                  "basketId": "B-7f3a",
                  "state": "active",
                  "currency": "PLN",
                  "items": [
                    {
                      "offerId": "OF-1001",
                      "seller": "UGREEN_POLSKA",
                      "title": "UGREEN Nexode Szybka Ładowarka Sieciowa USB 2x USB Typ C Zasilacz QC PD 65W",
                      "picture": "img-1001",
                      "quantity": 1,
                      "selected": true,
                      "availability": { "status": "available", "stale": false },
                      "currentPrice": { "amount": 99890, "currency": "PLN", "kind": "charge" },
                      "discount": { "amount": 0, "currency": "PLN", "kind": "discount" },
                      "lineTotal": { "amount": 99890, "currency": "PLN", "kind": "charge" }
                    }
                  ],
                  "shipments": [
                    {
                      "seller": "UGREEN_POLSKA",
                      "items": ["OF-1001"],
                      "productValue": { "amount": 99890, "currency": "PLN", "kind": "charge" },
                      "delivery": { "amount": 9990, "currency": "PLN", "kind": "charge" }
                    }
                  ],
                  "totals": {
                    "productValue": { "amount": 99890, "currency": "PLN", "kind": "charge" },
                    "discountValue": { "amount": 0, "currency": "PLN", "kind": "discount" },
                    "delivery": { "amount": 9990, "currency": "PLN", "kind": "charge" },
                    "totalWithDelivery": { "amount": 109880, "currency": "PLN", "kind": "charge" }
                  },
                  "deliveryEstimates": [ %s ]
                }
                """.formatted(A_DATE);

    @Test
    void rendersAnEmptyBasketAsStepTwoOfTheContractStatesIt() {
        JsonAssert.assertThat(contentOf(aSnapshotOf(anEmptyBasket()))).isExactlyLike(STEP_TWO);
    }

    @Test
    void rendersOneSelectedRowWithItsShipmentAndItsTotalsAsStepThreeDoes() {
        JsonAssert.assertThat(contentOf(aSnapshotOf(aBasketWith(aFirstItem())))).isExactlyLike(STEP_THREE);
    }

    @Test
    void keepsTheLineTotalOfADeselectedRowAndDropsItFromTheShipmentAsStepTwelveDoes() {
        JsonAssert.assertThat(contentOf(aSnapshotOf(
                aBasketWith(aFirstItem(), aSecondItem().withSelection(false))))).hasFieldsLike(STEP_TWELVE);
    }

    @Test
    void leavesAnUnavailableRowOutOfTheShipmentsAndOutOfTheTotalsAsStepTwentyDoes() {
        JsonAssert.assertThat(contentOf(aSnapshotOf(aBasketWith(aFirstItem(), anOutOfStockItem().withSelection(false),
                anUnavailableItem())))).hasFieldsLike(STEP_TWENTY);
    }

    @Test
    void answersNoEstimateWhenNoShipmentIsRendered() {
        JsonAssert.assertThat(contentOf(aSnapshotOf(aBasketWith(aFirstItem().withSelection(false))))).hasFieldsLike("""
                { "items": [ { "offerId": "OF-1001", "selected": false } ], "shipments": [], "deliveryEstimates": [] }
                """);
    }

    @Test
    void namesTheReasonOfAShipmentWhoseDateCannotExistAndKeepsItsRows() {
        JsonAssert.assertThat(contentOf(aSnapshotOf(aBasketWith(aFirstItem(), anOutOfStockItem())))).hasFieldsLike("""
                {
                  "shipments": [ { "seller": "UGREEN_POLSKA", "items": ["OF-1001", "OF-1002"] } ],
                  "deliveryEstimates": [
                    {
                      "seller": "UGREEN_POLSKA",
                      "eta_date": null,
                      "dispatch_day": null,
                      "transit_days": null,
                      "calendar": null,
                      "reason": "OUT_OF_STOCK",
                      "blocked_items": [ { "offer_number": "OF-1002", "reason": "OUT_OF_STOCK" } ]
                    }
                  ]
                }
                """);
    }

    @Test
    void groupsTwoSellersIntoTwoShipmentsAndOneEstimateEach() {
        JsonAssert.assertThat(contentOf(aSnapshotOf(
                aBasketWith(aFirstItem(), aSecondItem(), aThirdItemOfAnotherSeller())))).hasFieldsLike("""
                {
                  "shipments": [
                    { "seller": "UGREEN_POLSKA", "items": ["OF-1001", "OF-1002"],
                      "productValue": { "amount": 199780 }, "delivery": { "amount": 9990 } },
                    { "seller": "ANKER_STORE", "items": ["OF-2007"],
                      "productValue": { "amount": 99890 }, "delivery": { "amount": 9990 } }
                  ],
                  "totals": { "productValue": { "amount": 299670 }, "delivery": { "amount": 19980 },
                              "totalWithDelivery": { "amount": 319650 } },
                  "deliveryEstimates": [
                    { "seller": "UGREEN_POLSKA", "eta_date": "2026-11-27", "transit_days": 1 },
                    { "seller": "ANKER_STORE", "eta_date": "2026-11-27", "transit_days": 1 }
                  ]
                }
                """);
    }

    private static BasketContent contentOf(Basket basket) {
        return BasketContent.of(basket,
                new BasketPriceCalculation(DeliveryRates.defaultRates()).calculate(basket, Channel.standard),
                estimates().of(basket.items(), null),
                DeliveryRates.defaultRates().rateFor(Channel.standard, BasketFixture.PLN));
    }

    private static ShipmentEstimates estimates() {
        FixtureOfferCatalog offers = aCatalog();
        offers.sells(FIRST_OFFER, 9);
        offers.sells(SECOND_OFFER, 9);
        offers.sells(THIRD_OFFER, 9);
        return BasketEstimateFixture.anEstimateOfTheSeededConfiguration(offers, BasketFixture.NOW, false);
    }
}
