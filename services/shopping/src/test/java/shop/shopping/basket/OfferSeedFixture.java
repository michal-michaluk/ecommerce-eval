package shop.shopping.basket;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import shop.shopping.basket.BasketConfiguration.OfferFixture;
import shop.shopping.basket.BasketConfiguration.OfferFixture.SeededOffer;
import shop.shopping.basket.BasketConfiguration.OfferFixture.StockAnswer;
import shop.shopping.money.Money;
import shop.shopping.offer.OfferFulfilment;
import shop.shopping.offer.OfferObservation;
import shop.shopping.offer.OfferRecord;

public class OfferSeedFixture {

    public static final String SELLER = BasketFixture.UGREEN;
    public static final String A_LOWER_CASE_CURRENCY = "pln";
    public static final long LIST_PRICE = 69900;
    public static final long CURRENT_PRICE = 64990;
    public static final long NO_DISCOUNT = 0;

    public static final Money A_CURRENT_PRICE_IN_PLN = new Money(CURRENT_PRICE, BasketFixture.PLN);
    public static final Money NO_DISCOUNT_IN_PLN = new Money(NO_DISCOUNT, BasketFixture.PLN, Money.Kind.discount);

    private static final List<StockAnswer> AN_ANSWER = List.of(new StockAnswer("9", null));

    public static final String SEEDED_WAREHOUSE = "WAW-1";

    private OfferSeedFixture() {
    }

    public static OfferFixture aFixtureOf(SeededOffer... offers) {
        return new OfferFixture(List.of(offers));
    }

    public static SeededOffer aSeededOffer(String offerId, String stock, Integer reads) {
        return new SeededOffer(offerId, SELLER, "Fixture offer " + offerId, "https://fixture.invalid/" + offerId + ".png",
                LIST_PRICE, CURRENT_PRICE, NO_DISCOUNT, A_LOWER_CASE_CURRENCY, null,
                List.of(new StockAnswer(stock, reads), new StockAnswer("0", null)), null, null, SEEDED_WAREHOUSE, null);
    }

    public static SeededOffer aSeededOfferNamingNoWarehouse(String offerId) {
        return new SeededOffer(offerId, SELLER, aTitleOf(offerId), aPictureOf(offerId),
                LIST_PRICE, CURRENT_PRICE, NO_DISCOUNT, A_LOWER_CASE_CURRENCY, null, AN_ANSWER, null, null, null, null);
    }

    public static SeededOffer aSeededOfferMadeToOrder(String offerId) {
        return new SeededOffer(offerId, SELLER, aTitleOf(offerId), aPictureOf(offerId),
                LIST_PRICE, CURRENT_PRICE, NO_DISCOUNT, A_LOWER_CASE_CURRENCY, null, AN_ANSWER, null, null,
                SEEDED_WAREHOUSE, true);
    }

    public static SeededOffer aSeededOfferWithoutTitle(String offerId) {
        return new SeededOffer(offerId, SELLER, null, aPictureOf(offerId),
                LIST_PRICE, CURRENT_PRICE, NO_DISCOUNT, BasketFixture.PLN, null, AN_ANSWER, null, null, SEEDED_WAREHOUSE, null);
    }

    public static SeededOffer aSeededOfferWithoutSeller(String offerId) {
        return new SeededOffer(offerId, null, aTitleOf(offerId), aPictureOf(offerId),
                LIST_PRICE, CURRENT_PRICE, NO_DISCOUNT, A_LOWER_CASE_CURRENCY, null, AN_ANSWER, null, null, SEEDED_WAREHOUSE, null);
    }

    public static SeededOffer aSeededOfferWithoutPicture(String offerId) {
        return new SeededOffer(offerId, SELLER, aTitleOf(offerId), null,
                LIST_PRICE, CURRENT_PRICE, NO_DISCOUNT, A_LOWER_CASE_CURRENCY, null, AN_ANSWER, null, null, SEEDED_WAREHOUSE, null);
    }

    public static SeededOffer aSeededOfferWithoutListPrice(String offerId) {
        return new SeededOffer(offerId, SELLER, aTitleOf(offerId), aPictureOf(offerId),
                null, CURRENT_PRICE, NO_DISCOUNT, A_LOWER_CASE_CURRENCY, null, AN_ANSWER, null, null, SEEDED_WAREHOUSE, null);
    }

    public static SeededOffer aSeededOfferWithoutCurrency(String offerId) {
        return new SeededOffer(offerId, SELLER, aTitleOf(offerId), aPictureOf(offerId),
                LIST_PRICE, CURRENT_PRICE, NO_DISCOUNT, null, null, AN_ANSWER, null, null, SEEDED_WAREHOUSE, null);
    }

    public static SeededOffer aSeededOfferWithABlankTitle(String offerId) {
        return new SeededOffer(offerId, SELLER, "  ", aPictureOf(offerId),
                LIST_PRICE, CURRENT_PRICE, NO_DISCOUNT, A_LOWER_CASE_CURRENCY, null, AN_ANSWER, null, null, SEEDED_WAREHOUSE, null);
    }

    public static SeededOffer aSeededOfferReadZeroTimes(String offerId) {
        return new SeededOffer(offerId, SELLER, aTitleOf(offerId), aPictureOf(offerId),
                LIST_PRICE, CURRENT_PRICE, NO_DISCOUNT, A_LOWER_CASE_CURRENCY, null,
                List.of(new StockAnswer("9", 0)), null, null, SEEDED_WAREHOUSE, null);
    }

    public static SeededOffer aSeededOfferWhoseStockWasNeverRead(String offerId) {
        return new SeededOffer(offerId, SELLER, aTitleOf(offerId), aPictureOf(offerId),
                LIST_PRICE, CURRENT_PRICE, NO_DISCOUNT, A_LOWER_CASE_CURRENCY, null,
                List.of(new StockAnswer(OfferObservation.Stock.NotRead.notRead.name(), null)), null, null, SEEDED_WAREHOUSE, null);
    }

    public static SeededOffer aSeededOfferWithoutAnswers(String offerId) {
        return new SeededOffer(offerId, SELLER, aTitleOf(offerId), aPictureOf(offerId),
                LIST_PRICE, CURRENT_PRICE, NO_DISCOUNT, A_LOWER_CASE_CURRENCY, null, null, null, null, SEEDED_WAREHOUSE, null);
    }

    public static SeededOffer aSeededOfferWithAnEmptyAnswerQueue(String offerId) {
        return new SeededOffer(offerId, SELLER, aTitleOf(offerId), aPictureOf(offerId),
                LIST_PRICE, CURRENT_PRICE, NO_DISCOUNT, A_LOWER_CASE_CURRENCY, null, List.of(), null, null, SEEDED_WAREHOUSE, null);
    }

    public static SeededOffer aSeededOfferWithoutId() {
        return new SeededOffer(null, SELLER, "Fixture offer without an id", "https://fixture.invalid/no-id.png",
                LIST_PRICE, CURRENT_PRICE, NO_DISCOUNT, A_LOWER_CASE_CURRENCY, null, AN_ANSWER, null, null, SEEDED_WAREHOUSE, null);
    }

    public static SeededOffer aSeededOfferThatCannotBeRead(String offerId) {
        return new SeededOffer(offerId, SELLER, aTitleOf(offerId), aPictureOf(offerId),
                LIST_PRICE, CURRENT_PRICE, NO_DISCOUNT, A_LOWER_CASE_CURRENCY, null, AN_ANSWER, "unreadable", null, SEEDED_WAREHOUSE, null);
    }

    public static SeededOffer aSeededOfferWithAnUnknownFault(String offerId, String fault) {
        return new SeededOffer(offerId, SELLER, aTitleOf(offerId), aPictureOf(offerId),
                LIST_PRICE, CURRENT_PRICE, NO_DISCOUNT, A_LOWER_CASE_CURRENCY, null, AN_ANSWER, fault, null, SEEDED_WAREHOUSE, null);
    }

    public static SeededOffer aSeededOfferThatCannotBeReadAfterTwoReads(String offerId) {
        return new SeededOffer(offerId, SELLER, aTitleOf(offerId), aPictureOf(offerId),
                LIST_PRICE, CURRENT_PRICE, NO_DISCOUNT, A_LOWER_CASE_CURRENCY, null, AN_ANSWER, "unreadable", 2, SEEDED_WAREHOUSE, null);
    }

    public static SeededOffer aSeededOfferWithAFaultAfterButNoFault(String offerId) {
        return new SeededOffer(offerId, SELLER, aTitleOf(offerId), aPictureOf(offerId),
                LIST_PRICE, CURRENT_PRICE, NO_DISCOUNT, A_LOWER_CASE_CURRENCY, null, AN_ANSWER, null, 2, SEEDED_WAREHOUSE, null);
    }

    private static String aTitleOf(String offerId) {
        return "Fixture offer " + offerId;
    }

    private static String aPictureOf(String offerId) {
        return "https://fixture.invalid/" + offerId + ".png";
    }
    public static OfferCatalog answering(OfferRecord... offers) {
        return new OfferCatalog() {

            @Override
            public List<OfferRecord> read(List<String> offerIds) {
                return List.of(offers);
            }

            @Override
            public Optional<OfferFulfilment> fulfilmentOf(String offerId) {
                return Optional.empty();
            }
        };
    }

    public static FixtureOfferCatalog aSeededCatalog(FixtureOfferCatalog.Offering... offerings) {
        return new FixtureOfferCatalog(OfferCatalogFixture.aClock(), List.of(offerings));
    }

    public static FixtureOfferCatalog.Offering anOnSaleSeed(String offerId, int... unitsPerRead) {
        List<OfferObservation.Stock> answers = Arrays.stream(unitsPerRead)
                .mapToObj(units -> (OfferObservation.Stock) new OfferObservation.Stock.Quantity(units))
                .toList();
        return new FixtureOfferCatalog.Offering(offerId, OfferCatalogFixture.aDescription(),
                FixtureOfferCatalog.SHIPS_FROM, OfferObservation.OfferState.onSale, answers,
                FixtureOfferCatalog.Failure.none, 0);
    }

    public static FixtureOfferCatalog.Offering anOnSaleSeedThatFaultsAfter(String offerId, int readsAnswered) {
        return new FixtureOfferCatalog.Offering(offerId, OfferCatalogFixture.aDescription(),
                FixtureOfferCatalog.SHIPS_FROM, OfferObservation.OfferState.onSale,
                List.of(new OfferObservation.Stock.Quantity(1)), FixtureOfferCatalog.Failure.serverError, readsAnswered);
    }

    public static FixtureOfferCatalog.Offering anUnreadableSeed(String offerId) {
        return new FixtureOfferCatalog.Offering(offerId, OfferCatalogFixture.aDescription(),
                FixtureOfferCatalog.SHIPS_FROM, OfferObservation.OfferState.onSale,
                List.of(OfferObservation.Stock.NotRead.notRead), FixtureOfferCatalog.Failure.serverError, 0);
    }

    public static FixtureOfferCatalog.Offering aDescribedRemoval(String offerId) {
        return new FixtureOfferCatalog.Offering(offerId, OfferCatalogFixture.aDescription(),
                FixtureOfferCatalog.SHIPS_FROM, OfferObservation.OfferState.removed,
                List.of(OfferObservation.Stock.NotRead.notRead), FixtureOfferCatalog.Failure.none, 0);
    }
}
