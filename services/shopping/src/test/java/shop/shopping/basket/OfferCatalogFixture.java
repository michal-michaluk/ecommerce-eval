package shop.shopping.basket;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.stream.IntStream;

import shop.shopping.money.Money;
import shop.shopping.offer.OfferRecord;
import shop.shopping.offer.OfferObservation;
import shop.shopping.offer.LastKnown;

public class OfferCatalogFixture {

    public static final String OFFER = BasketFixture.FIRST_OFFER;
    public static final String ANOTHER_OFFER = BasketFixture.SECOND_OFFER;
    public static final String SELLER = BasketFixture.UGREEN;

    public static final Instant READ_AT = BasketFixture.NOW;
    public static final Instant AN_EARLIER_READ_AT = READ_AT.minusSeconds(3_600);
    public static final Instant A_LATER_READ_AT = READ_AT.plusSeconds(3_600);

    public static final int SOME_UNITS = 12;
    public static final int ONE_UNIT = 1;
    public static final int NO_UNITS = 0;
    public static final int A_NEGATIVE_COUNT = -1;

    public static final long LIST_PRICE = 109890;
    public static final long CURRENT_PRICE = 99890;
    public static final long DISCOUNT = 10000;

    public static final Money A_CHARGED_PRICE = new Money(CURRENT_PRICE, BasketFixture.PLN, Money.Kind.charge);
    public static final Money A_DISCOUNTED_AMOUNT = new Money(DISCOUNT, BasketFixture.PLN, Money.Kind.discount);

    private static final int A_BASKET_FULL_OF_OFFERS = 20;

    private OfferCatalogFixture() {
    }

    public static Clock aClock() {
        return Clock.fixed(READ_AT, ZoneOffset.UTC);
    }

    public static FixtureOfferCatalog aCatalog() {
        return new FixtureOfferCatalog(aClock());
    }

    public static OfferRecord anOfferOnSaleWithStock(int units) {
        return anOfferOnSaleWithStockReadAt(units, READ_AT);
    }

    public static OfferRecord anOfferOnSaleWithStockReadAt(int units, Instant readAt) {
        return aRecord(OFFER, aDescription(), OfferObservation.OfferState.onSale, units, readAt);
    }

    public static OfferRecord anOfferWhoseStockWasNotRead() {
        return new OfferRecord(OFFER, aDescription(), OfferObservation.OfferState.onSale,
                OfferObservation.Stock.NotRead.notRead, READ_AT);
    }

    public static OfferRecord anUnreadOfferDescribing(OfferRecord.OfferDescription description) {
        return new OfferRecord(OFFER, description, OfferObservation.OfferState.notRead,
                OfferObservation.Stock.NotRead.notRead, READ_AT);
    }

    public static OfferRecord aWithdrawnOffer() {
        return new OfferRecord(OFFER, null, OfferObservation.OfferState.removed,
                OfferObservation.Stock.NotRead.notRead, READ_AT);
    }

    public static OfferRecord aFailedRead() {
        return aFailedReadReadAt(READ_AT);
    }

    public static OfferRecord aFailedReadReadAt(Instant readAt) {
        return new OfferRecord(OFFER, null, OfferObservation.OfferState.notRead,
                OfferObservation.Stock.NotRead.notRead, readAt);
    }

    public static OfferRecord anOfferOf(String offerId, OfferObservation.OfferState offerState, Instant readAt) {
        return aRecord(offerId, aDescription(), offerState, SOME_UNITS, readAt);
    }

    public static OfferRecord anOfferSoldBy(String seller) {
        return new OfferRecord(OFFER, aDescriptionSoldBy(seller), OfferObservation.OfferState.onSale,
                new OfferObservation.Stock.Quantity(SOME_UNITS), READ_AT);
    }

    public static OfferRecord anOfferPricedIn(String currency) {
        return anOfferPricedInFrom(currency, SELLER);
    }

    public static OfferRecord anOfferPricedInFrom(String currency, String seller) {
        return new OfferRecord(OFFER, aDescriptionIn(currency, seller), OfferObservation.OfferState.onSale,
                new OfferObservation.Stock.Quantity(SOME_UNITS), READ_AT);
    }

    public static OfferRecord.OfferDescription aDescriptionIn(String currency) {
        return aDescriptionIn(currency, SELLER);
    }

    public static OfferRecord.OfferDescription aDescriptionIn(String currency, String seller) {
        OfferRecord.OfferDescription described = aDescription();
        return new OfferRecord.OfferDescription(seller, described.title(), described.pictureUrl(),
                new Money(LIST_PRICE, currency), new Money(CURRENT_PRICE, currency),
                new Money(DISCOUNT, currency, Money.Kind.discount));
    }

    public static OfferRecord withoutTitle() {
        return new OfferRecord(OFFER, aDescriptionWithoutATitle(), OfferObservation.OfferState.onSale,
                new OfferObservation.Stock.Quantity(SOME_UNITS), READ_AT);
    }

    public static OfferObservationCommand aPriceChangeOf(String offerId, Instant readAt, long currentPrice) {
        return OfferObservationCommand.refreshed(offerId, readAt,
                new OfferObservationCommand.OfferSnapshot(null, null,
                        new Money(currentPrice, BasketFixture.PLN, Money.Kind.charge), null));
    }

    public static OfferObservationCommand aDiscountChangeIn(String offerId, Instant readAt, String currency,
            long discount) {
        return OfferObservationCommand.refreshed(offerId, readAt,
                new OfferObservationCommand.OfferSnapshot(null, null, null,
                        new Money(discount, currency, Money.Kind.discount)));
    }

    public static OfferObservationCommand aPriceChangeIn(String offerId, Instant readAt, String currency,
            long currentPrice) {
        return OfferObservationCommand.refreshed(offerId, readAt,
                new OfferObservationCommand.OfferSnapshot(null, null,
                        new Money(currentPrice, currency, Money.Kind.charge), null));
    }

    public static OfferRecord withoutASeller(String offerId) {
        return new OfferRecord(offerId, aDescriptionWithoutASeller(), OfferObservation.OfferState.onSale,
                new OfferObservation.Stock.Quantity(SOME_UNITS), READ_AT);
    }

    public static OfferRecord.OfferDescription aDescription() {
        return new OfferRecord.OfferDescription(SELLER, "UGREEN Nexode 65W", "img-1001",
                new Money(LIST_PRICE, BasketFixture.PLN), new Money(CURRENT_PRICE, BasketFixture.PLN),
                new Money(DISCOUNT, BasketFixture.PLN, Money.Kind.discount));
    }

    public static OfferRecord.OfferDescription aDescriptionSoldBy(String seller) {
        OfferRecord.OfferDescription described = aDescription();
        return new OfferRecord.OfferDescription(seller, described.title(), described.pictureUrl(), described.price(),
                described.currentPrice(), described.discount());
    }

    public static OfferRecord.OfferDescription aDescriptionWithoutATitle() {
        OfferRecord.OfferDescription described = aDescription();
        return new OfferRecord.OfferDescription(described.seller(), null, described.pictureUrl(),
                described.price(), described.currentPrice(), described.discount());
    }

    public static OfferRecord withoutAPrice() {
        return new OfferRecord(OFFER, aDescriptionWithoutAPrice(), OfferObservation.OfferState.onSale,
                new OfferObservation.Stock.Quantity(SOME_UNITS), READ_AT);
    }

    private static OfferRecord.OfferDescription aDescriptionWithoutAPrice() {
        OfferRecord.OfferDescription described = aDescription();
        return new OfferRecord.OfferDescription(described.seller(), described.title(), described.pictureUrl(),
                described.price(), null, null);
    }

    public static OfferRecord.OfferDescription aDescriptionWithoutASeller() {
        OfferRecord.OfferDescription described = aDescription();
        return new OfferRecord.OfferDescription(null, described.title(), described.pictureUrl(), described.price(),
                described.currentPrice(), described.discount());
    }

    public static OfferRecord.OfferDescription aDescriptionPricedIn(Money currentPrice) {
        OfferRecord.OfferDescription described = aDescription();
        return new OfferRecord.OfferDescription(described.seller(), described.title(), described.pictureUrl(),
                described.price(), currentPrice, described.discount());
    }

    public static LastKnown aSnapshotOfTheAnswer() {
        return new LastKnown("UGREEN Nexode 65W", "img-1001", A_CHARGED_PRICE, A_DISCOUNTED_AMOUNT);
    }

    public static List<String> anOfferIdPerRow() {
        return IntStream.range(0, A_BASKET_FULL_OF_OFFERS)
                .mapToObj(row -> "OF-" + (2_000 + row))
                .toList();
    }

    public static OfferObservationCommand aCommandOf(OfferRecord record) {
        return OfferObservationCommand.of(record);
    }

    private static OfferRecord aRecord(String offerId, OfferRecord.OfferDescription description,
            OfferObservation.OfferState offerState, int units, Instant readAt) {
        return new OfferRecord(offerId, description, offerState, new OfferObservation.Stock.Quantity(units), readAt);
    }
}
