package shop.shopping.basket;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import shop.shopping.offer.Availability;
import shop.shopping.order.ArchivedBasket;
import shop.shopping.handover.CheckoutHandovers;
import shop.shopping.money.Money;
import shop.shopping.money.MoneyFixture;
import shop.shopping.error.ShoppingException;
import shop.shopping.customer.CustomerId;
import shop.shopping.customer.Caller;
import shop.shopping.customer.Channel;
import shop.shopping.offer.LastKnown;
import shop.shopping.delivery.DeliveryRates;
import shop.shopping.offer.OfferFulfilment;
import shop.shopping.offer.OfferRecord;

public class BasketFixture {

    public static final BasketId BASKET_ID = new BasketId("B-7f3a");
    public static final CustomerId CUSTOMER_ID = new CustomerId("C-42");
    public static final String PLN = MoneyFixture.PLN;
    public static final String EUR = "EUR";
    public static final Instant NOW = Instant.parse("2026-11-26T10:00:00Z");
    public static final String UGREEN = "UGREEN_POLSKA";
    public static final String ANKER = "ANKER_STORE";
    public static final String FIRST_OFFER = "OF-1001";
    public static final String SECOND_OFFER = "OF-1002";
    public static final String THIRD_OFFER = "OF-2007";

    private BasketFixture() {
    }

    public static BasketEditor anEmptyBasket() {
        return BasketEditor.openBasketFor(BASKET_ID, CUSTOMER_ID, PLN);
    }

    public static BasketEditor aBasketWith(BasketItem... items) {
        return new BasketEditor(BASKET_ID, new ArrayList<>(), CUSTOMER_ID, PLN,
                new ArrayList<>(List.of(items)), BasketState.active, 0, null);
    }

    public static BasketEditor aBasketWithIn(String currency, BasketItem... items) {
        return new BasketEditor(BASKET_ID, new ArrayList<>(), CUSTOMER_ID, currency,
                new ArrayList<>(List.of(items)), BasketState.active, 0, null);
    }

    public static BasketEditor aBasketOf(BasketId basketId, CustomerId customerId, BasketItem... items) {
        return new BasketEditor(basketId, new ArrayList<>(), customerId, PLN,
                new ArrayList<>(List.of(items)), BasketState.active, 0, null);
    }

    public static BasketEditor anArchivedBasketWith(BasketItem... items) {
        return new BasketEditor(BASKET_ID, new ArrayList<>(), CUSTOMER_ID, PLN,
                new ArrayList<>(List.of(items)), BasketState.archived, 0, null);
    }

    public static BasketEditor aBasketFor(BasketId basketId, CustomerId customerId) {
        return BasketEditor.openBasketFor(basketId, customerId, PLN);
    }

    public static BasketEditor anArchivedBasketFor(BasketId basketId, CustomerId customerId, BasketItem... items) {
        return new BasketEditor(basketId, new ArrayList<>(), customerId, PLN,
                new ArrayList<>(List.of(items)), BasketState.archived, 0, null);
    }

    public static BasketId anotherBasketId() {
        return new BasketId("B-another");
    }

    public static BasketItem aFirstItem() {
        return anItem(FIRST_OFFER, UGREEN, 1, Availability.available());
    }

    public static BasketItem aSecondItem() {
        return anItem(SECOND_OFFER, UGREEN, 1, Availability.available());
    }

    public static BasketItem aThirdItemOfAnotherSeller() {
        return anItem(THIRD_OFFER, ANKER, 1, Availability.available());
    }

    public static BasketItem anItem(String offerId, String seller, int quantity, Availability availability) {
        return new BasketItem(offerId, seller, quantity, true, availability, aLastKnown(), NOW);
    }

    public static BasketItem anItemReadAt(String offerId, Instant readAt) {
        return new BasketItem(offerId, UGREEN, 1, true, Availability.available(), aLastKnown(), readAt);
    }

    public static BasketItem anItemPricedIn(String offerId, String currency) {
        return new BasketItem(offerId, UGREEN, 1, true, Availability.available(),
                new LastKnown("UGREEN Nexode 65W", "img-1001", new Money(99890, currency),
                        Money.zero(currency, Money.Kind.discount)), NOW);
    }

    public static BasketItem anItemReadAsStale() {
        return anItem(FIRST_OFFER, UGREEN, 1, Availability.availableWithoutStockRead());
    }

    public static BasketItem anOutOfStockItem() {
        return anItem(SECOND_OFFER, UGREEN, 1, Availability.outOfStock());
    }

    public static BasketItem anUnavailableItem() {
        return anItem(THIRD_OFFER, ANKER, 1, Availability.removed());
    }

    public static BasketItem anItemInAnotherCurrency() {
        return new BasketItem(FIRST_OFFER, UGREEN, 1, true, Availability.available(),
                new LastKnown("UGREEN Nexode", "img-1001",
                        MoneyFixture.anAmountIn(99890, "EUR"), Money.zero("EUR", Money.Kind.discount)), NOW);
    }

    public static BasketItem aRowFromBeforeTheReadInstantWasKept() {
        return new BasketItem(FIRST_OFFER, UGREEN, 1, true, Availability.available(), aLastKnown(), null);
    }

    public static LastKnown aLastKnownPricedInTwoCurrencies() {
        return new LastKnown("UGREEN Nexode", "img-1001",
                MoneyFixture.aCurrentPrice(), Money.zero(EUR, Money.Kind.discount));
    }

    public static LastKnown aLastKnown() {
        return new LastKnown(
                "UGREEN Nexode Szybka Ładowarka Sieciowa USB 2x USB Typ C Zasilacz QC PD 65W",
                "img-1001", MoneyFixture.aCurrentPrice(), Money.zero(PLN, Money.Kind.discount));
    }

    public static BasketSelection.Item selectionOf(String offerId) {
        return new BasketSelection.Item(offerId);
    }

    public static BasketSelection.Shipment shipmentOf(String seller) {
        return new BasketSelection.Shipment(seller);
    }

    public static BasketSelection.All wholeBasket() {
        return new BasketSelection.All();
    }

    public static Basket aSnapshotOf(BasketEditor basket) {
        return basket.toSnapshot();
    }

    public static String aBasketCurrency() {
        return PLN;
    }

    public static BasketService aServiceWith(FakeBasketRepository baskets, CheckoutHandovers checkouts) {
        return aServiceAt(NOW, baskets, checkouts);
    }

    public static BasketService aServiceAt(Instant now, FakeBasketRepository baskets, CheckoutHandovers checkouts) {
        return aServiceOf(aBasketCurrency(), now, baskets, checkouts);
    }

    public static BasketService aServiceOf(String currency, FakeBasketRepository baskets,
            CheckoutHandovers checkouts) {
        return aServiceOf(currency, NOW, baskets, checkouts);
    }

    public static BasketService aServiceOf(String currency, Instant now, FakeBasketRepository baskets,
            CheckoutHandovers checkouts) {
        return aServiceOf(currency, now, baskets, anInertCatalog(), checkouts);
    }

    public static BasketService aServiceOf(String currency, Instant now, FakeBasketRepository baskets,
            OfferCatalog offers, CheckoutHandovers checkouts) {
        return new BasketService(baskets, currency, new BasketPriceCalculation(DeliveryRates.defaultRates()),
                BasketEstimateFixture.anEstimateWithoutConfiguration(offers, now), offers, checkouts,
                Clock.fixed(now, ZoneOffset.UTC));
    }

    public static BasketService aServiceCharging(DeliveryRates rates, FakeBasketRepository baskets,
            CheckoutHandovers checkouts) {
        return new BasketService(baskets, aBasketCurrency(), new BasketPriceCalculation(rates),
                BasketEstimateFixture.anEstimateWithoutConfiguration(anInertCatalog(), NOW), anInertCatalog(),
                checkouts, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    public static FixtureOfferCatalog aCatalog() {
        return new FixtureOfferCatalog(Clock.fixed(NOW, ZoneOffset.UTC));
    }

    public static OfferCatalog anInertCatalog() {
        return new OfferCatalog() {

            @Override
            public List<OfferRecord> read(List<String> offerIds) {
                return List.of();
            }

            @Override
            public Optional<OfferFulfilment> fulfilmentOf(String offerId) {
                return Optional.empty();
            }
        };
    }

    public static Caller aCaller() {
        return aCallerOf(CUSTOMER_ID);
    }

    public static Caller aCallerOf(CustomerId customerId) {
        return new Caller(customerId, Channel.standard);
    }

    public static ShoppingException aRefusalOf(ShoppingException.Error error, Object... details) {
        return new ShoppingException(error, details);
    }

    public static CustomerId aFreshCustomer() {
        return new CustomerId("C-" + UUID.randomUUID().toString().substring(0, 8));
    }

    public static ArchivedBasket anOrderClosing(BasketId basketId) {
        return new ArchivedBasket(basketId.value(), "CO-1a2b3c4d", NOW);
    }
}
