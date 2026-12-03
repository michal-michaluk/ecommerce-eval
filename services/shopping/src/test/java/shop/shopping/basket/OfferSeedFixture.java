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

/**
 * D67's seed as tests build it: one offer of the deployment's configuration document, the catalog those offers make, and the
 * two offers the contract's own sequence needs beyond a plain one — a row that runs out of stock after some reads and an offer
 * the provider has withdrawn while still describing it.
 *
 * <p>Both sides of the seed are here because they are one fact stated twice: {@link #aSeededOffer} is the YAML a deployment
 * writes ({@code basket.offer-fixture.offers}), {@link #anOnSaleSeed} is what the wiring makes of it, and the contract's step
 * 15 depends on the first surviving the second unchanged. The currencies stay lower-case on the settings side on purpose — a
 * deployment may write {@code pln}, and normalising it is the wiring's job, not the document's.
 */
public class OfferSeedFixture {

    public static final String SELLER = BasketFixture.UGREEN;
    public static final String A_LOWER_CASE_CURRENCY = "pln";
    public static final long LIST_PRICE = 69900;
    public static final long CURRENT_PRICE = 64990;
    public static final long NO_DISCOUNT = 0;

    /** The price and the discount the seed states, as the row carries them: a charge and a discount of one currency (D40). */
    public static final Money A_CURRENT_PRICE_IN_PLN = new Money(CURRENT_PRICE, BasketFixture.PLN);
    public static final Money NO_DISCOUNT_IN_PLN = new Money(NO_DISCOUNT, BasketFixture.PLN, Money.Kind.discount);

    private static final List<StockAnswer> AN_ANSWER = List.of(new StockAnswer("9", null));

    /**
     * The warehouse every seeded offer ships from: the one the deployed configuration states a cut-off for
     * ({@code WAW-1 × DPD × smart}), so a seeded row belongs to a shipment element 07 can date.
     */
    public static final String SEEDED_WAREHOUSE = "WAW-1";

    private OfferSeedFixture() {
    }

    /**
     * The {@code basket.offer-fixture.*} block one deployment states.
     *
     * @param offers the seeded offers, in the order the document lists them
     * @return the block as it binds
     */
    public static OfferFixture aFixtureOf(SeededOffer... offers) {
        return new OfferFixture(List.of(offers));
    }

    /**
     * One offer of that block, answering {@code stock} for {@code reads} reads and no units from the next read on.
     *
     * @param offerId the offer the deployment seeds
     * @param stock   the warehouse's answer for the first reads, a count or {@code notRead}
     * @param reads   how many reads it holds for, absent for one
     * @return the seeded offer as it binds
     */
    public static SeededOffer aSeededOffer(String offerId, String stock, Integer reads) {
        return new SeededOffer(offerId, SELLER, "Fixture offer " + offerId, "https://fixture.invalid/" + offerId + ".png",
                LIST_PRICE, CURRENT_PRICE, NO_DISCOUNT, A_LOWER_CASE_CURRENCY, null,
                List.of(new StockAnswer(stock, reads), new StockAnswer("0", null)), null, null, SEEDED_WAREHOUSE, null);
    }

    /**
     * One offer of that block whose provider names no warehouse — the shipment it belongs to has no date to state
     * ({@code NO_LEG_DATA}, element 07 RULE-6), exactly as the page answers the same offer.
     *
     * @param offerId the offer the deployment seeds
     * @return the seeded offer as it binds
     */
    public static SeededOffer aSeededOfferNamingNoWarehouse(String offerId) {
        return new SeededOffer(offerId, SELLER, aTitleOf(offerId), aPictureOf(offerId),
                LIST_PRICE, CURRENT_PRICE, NO_DISCOUNT, A_LOWER_CASE_CURRENCY, null, AN_ANSWER, null, null, null, null);
    }

    /**
     * One offer of that block that is made to order — the shipment states {@code CUSTOM_ORDER} instead of walking a lane.
     *
     * @param offerId the offer the deployment seeds
     * @return the seeded offer as it binds
     */
    public static SeededOffer aSeededOfferMadeToOrder(String offerId) {
        return new SeededOffer(offerId, SELLER, aTitleOf(offerId), aPictureOf(offerId),
                LIST_PRICE, CURRENT_PRICE, NO_DISCOUNT, A_LOWER_CASE_CURRENCY, null, AN_ANSWER, null, null,
                SEEDED_WAREHOUSE, true);
    }

    /**
     * One offer of that block that names no title — the seed that describes no row and must fail the pod, not step 3.
     *
     * @param offerId the offer the deployment seeds
     * @return the seeded offer as it binds
     */
    public static SeededOffer aSeededOfferWithoutTitle(String offerId) {
        return new SeededOffer(offerId, SELLER, null, aPictureOf(offerId),
                LIST_PRICE, CURRENT_PRICE, NO_DISCOUNT, BasketFixture.PLN, null, AN_ANSWER, null, null, SEEDED_WAREHOUSE, null);
    }

    /**
     * One offer of that block that names no seller — the field RULE-7 groups the row into a shipment by, so a seed without it
     * describes no row either.
     *
     * @param offerId the offer the deployment seeds
     * @return the seeded offer as it binds
     */
    public static SeededOffer aSeededOfferWithoutSeller(String offerId) {
        return new SeededOffer(offerId, null, aTitleOf(offerId), aPictureOf(offerId),
                LIST_PRICE, CURRENT_PRICE, NO_DISCOUNT, A_LOWER_CASE_CURRENCY, null, AN_ANSWER, null, null, SEEDED_WAREHOUSE, null);
    }

    /**
     * One offer of that block that names no picture — a row renders one, so an offer that names none cannot answer it.
     *
     * @param offerId the offer the deployment seeds
     * @return the seeded offer as it binds
     */
    public static SeededOffer aSeededOfferWithoutPicture(String offerId) {
        return new SeededOffer(offerId, SELLER, aTitleOf(offerId), null,
                LIST_PRICE, CURRENT_PRICE, NO_DISCOUNT, A_LOWER_CASE_CURRENCY, null, AN_ANSWER, null, null, SEEDED_WAREHOUSE, null);
    }

    /**
     * One offer of that block that names no list price — the one amount no row may hold yet every offer must state (D53).
     *
     * @param offerId the offer the deployment seeds
     * @return the seeded offer as it binds
     */
    public static SeededOffer aSeededOfferWithoutListPrice(String offerId) {
        return new SeededOffer(offerId, SELLER, aTitleOf(offerId), aPictureOf(offerId),
                null, CURRENT_PRICE, NO_DISCOUNT, A_LOWER_CASE_CURRENCY, null, AN_ANSWER, null, null, SEEDED_WAREHOUSE, null);
    }

    /**
     * One offer of that block that names no currency — the one property every amount of the offer is read in.
     *
     * @param offerId the offer the deployment seeds
     * @return the seeded offer as it binds
     */
    public static SeededOffer aSeededOfferWithoutCurrency(String offerId) {
        return new SeededOffer(offerId, SELLER, aTitleOf(offerId), aPictureOf(offerId),
                LIST_PRICE, CURRENT_PRICE, NO_DISCOUNT, null, null, AN_ANSWER, null, null, SEEDED_WAREHOUSE, null);
    }

    /**
     * One offer of that block whose title is stated but empty — present in the document, describing nothing.
     *
     * @param offerId the offer the deployment seeds
     * @return the seeded offer as it binds
     */
    public static SeededOffer aSeededOfferWithABlankTitle(String offerId) {
        return new SeededOffer(offerId, SELLER, "  ", aPictureOf(offerId),
                LIST_PRICE, CURRENT_PRICE, NO_DISCOUNT, A_LOWER_CASE_CURRENCY, null, AN_ANSWER, null, null, SEEDED_WAREHOUSE, null);
    }

    /**
     * One offer of that block whose queue holds an answer for no read at all — a count that can never be handed out.
     *
     * @param offerId the offer the deployment seeds
     * @return the seeded offer as it binds
     */
    public static SeededOffer aSeededOfferReadZeroTimes(String offerId) {
        return new SeededOffer(offerId, SELLER, aTitleOf(offerId), aPictureOf(offerId),
                LIST_PRICE, CURRENT_PRICE, NO_DISCOUNT, A_LOWER_CASE_CURRENCY, null,
                List.of(new StockAnswer("9", 0)), null, null, SEEDED_WAREHOUSE, null);
    }

    /**
     * One offer of that block whose warehouse answered {@code notRead} — the read that says nothing about stock (A5).
     *
     * @param offerId the offer the deployment seeds
     * @return the seeded offer as it binds
     */
    public static SeededOffer aSeededOfferWhoseStockWasNeverRead(String offerId) {
        return new SeededOffer(offerId, SELLER, aTitleOf(offerId), aPictureOf(offerId),
                LIST_PRICE, CURRENT_PRICE, NO_DISCOUNT, A_LOWER_CASE_CURRENCY, null,
                List.of(new StockAnswer(OfferObservation.Stock.NotRead.notRead.name(), null)), null, null, SEEDED_WAREHOUSE, null);
    }

    /**
     * One offer of that block that states no queue — an offer whose stock nobody reads at all (A5).
     *
     * @param offerId the offer the deployment seeds
     * @return the seeded offer as it binds
     */
    public static SeededOffer aSeededOfferWithoutAnswers(String offerId) {
        return new SeededOffer(offerId, SELLER, aTitleOf(offerId), aPictureOf(offerId),
                LIST_PRICE, CURRENT_PRICE, NO_DISCOUNT, A_LOWER_CASE_CURRENCY, null, null, null, null, SEEDED_WAREHOUSE, null);
    }

    /**
     * One offer of that block whose queue is stated but empty — an offer nobody read either.
     *
     * @param offerId the offer the deployment seeds
     * @return the seeded offer as it binds
     */
    public static SeededOffer aSeededOfferWithAnEmptyAnswerQueue(String offerId) {
        return new SeededOffer(offerId, SELLER, aTitleOf(offerId), aPictureOf(offerId),
                LIST_PRICE, CURRENT_PRICE, NO_DISCOUNT, A_LOWER_CASE_CURRENCY, null, List.of(), null, null, SEEDED_WAREHOUSE, null);
    }

    /**
     * One entry of that block that names no offer at all — a row of the document that matches nothing the provider reads.
     *
     * @return the seeded offer as it binds
     */
    public static SeededOffer aSeededOfferWithoutId() {
        return new SeededOffer(null, SELLER, "Fixture offer without an id", "https://fixture.invalid/no-id.png",
                LIST_PRICE, CURRENT_PRICE, NO_DISCOUNT, A_LOWER_CASE_CURRENCY, null, AN_ANSWER, null, null, SEEDED_WAREHOUSE, null);
    }

    /**
     * One entry of that block whose provider refuses the call for it — the fault element 06 A4 renders as
     * {@code unavailable} + {@code stale} (DoD18).
     *
     * @param offerId the offer the provider will not answer about
     * @return the seeded offer as it binds
     */
    public static SeededOffer aSeededOfferThatCannotBeRead(String offerId) {
        return new SeededOffer(offerId, SELLER, aTitleOf(offerId), aPictureOf(offerId),
                LIST_PRICE, CURRENT_PRICE, NO_DISCOUNT, A_LOWER_CASE_CURRENCY, null, AN_ANSWER, "unreadable", null, SEEDED_WAREHOUSE, null);
    }

    /**
     * One entry of that block whose {@code fault} states something no failure models — a seed that must stop the pod rather
     * than answer as a healthy provider (DoD18).
     *
     * @param offerId the offer the seed states
     * @param fault   the value no mapping accepts
     * @return the seeded offer as it binds
     */
    public static SeededOffer aSeededOfferWithAnUnknownFault(String offerId, String fault) {
        return new SeededOffer(offerId, SELLER, aTitleOf(offerId), aPictureOf(offerId),
                LIST_PRICE, CURRENT_PRICE, NO_DISCOUNT, A_LOWER_CASE_CURRENCY, null, AN_ANSWER, fault, null, SEEDED_WAREHOUSE, null);
    }

    /**
     * One entry of that block whose fault takes hold only after two reads — the seed that lets an add store the row and greys it
     * on the next read, which is the only way element 06 A4 is observable over HTTP (DoD18).
     *
     * @param offerId the offer the provider stops answering about
     * @return the seeded offer as it binds
     */
    public static SeededOffer aSeededOfferThatCannotBeReadAfterTwoReads(String offerId) {
        return new SeededOffer(offerId, SELLER, aTitleOf(offerId), aPictureOf(offerId),
                LIST_PRICE, CURRENT_PRICE, NO_DISCOUNT, A_LOWER_CASE_CURRENCY, null, AN_ANSWER, "unreadable", 2, SEEDED_WAREHOUSE, null);
    }

    /**
     * One entry of that block that states a read count for a fault it never names — a seed that means nothing and must stop the
     * pod rather than be read as "healthy from the first read on".
     *
     * @param offerId the offer the seed states
     * @return the seeded offer as it binds
     */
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
    /**
     * The catalog a test that answers a read itself wants: every asked id answered with the records it states, and no warehouse
     * named — the shipment then has no date to state, so the test stays about its own element.
     *
     * @param offers the records every read answers
     * @return the catalog, an adapter of the test's own
     */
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

    /**
     * The catalog a deployment's seed makes, as the port answers from it.
     *
     * @param offerings the offers the wiring converted
     * @return the adapter, seeded, with the queue each offer was given
     */
    public static FixtureOfferCatalog aSeededCatalog(FixtureOfferCatalog.Offering... offerings) {
        return new FixtureOfferCatalog(OfferCatalogFixture.aClock(), List.of(offerings));
    }

    /**
     * An offer on sale that answers the given units, one per read, the last repeating — the queue step 15 reads.
     *
     * @param offerId      the offer the deployment seeds
     * @param unitsPerRead the warehouse's answer for each read, in order
     * @return the offering the adapter is seeded with
     */
    public static FixtureOfferCatalog.Offering anOnSaleSeed(String offerId, int... unitsPerRead) {
        List<OfferObservation.Stock> answers = Arrays.stream(unitsPerRead)
                .mapToObj(units -> (OfferObservation.Stock) new OfferObservation.Stock.Quantity(units))
                .toList();
        return new FixtureOfferCatalog.Offering(offerId, OfferCatalogFixture.aDescription(),
                FixtureOfferCatalog.SHIPS_FROM, OfferObservation.OfferState.onSale, answers,
                FixtureOfferCatalog.Failure.none, 0);
    }

    /**
     * An offer the provider stops answering about after the read count it is given — the transition element 06 A4 needs and no
     * test-only injection can produce in a running pod (DoD18).
     *
     * @param offerId       the offer the provider stops answering about
     * @param readsAnswered how many reads still answer normally
     * @return the offering the adapter is seeded with
     */
    public static FixtureOfferCatalog.Offering anOnSaleSeedThatFaultsAfter(String offerId, int readsAnswered) {
        return new FixtureOfferCatalog.Offering(offerId, OfferCatalogFixture.aDescription(),
                FixtureOfferCatalog.SHIPS_FROM, OfferObservation.OfferState.onSale,
                List.of(new OfferObservation.Stock.Quantity(1)), FixtureOfferCatalog.Failure.serverError, readsAnswered);
    }

    /**
     * An offer the provider refuses to answer about — the seed that makes a rendered row {@code unavailable} and
     * {@code stale} without any test-only injection (element 06 A4, DoD18).
     *
     * @param offerId the offer the provider will not answer about
     * @return the offering the adapter is seeded with
     */
    public static FixtureOfferCatalog.Offering anUnreadableSeed(String offerId) {
        return new FixtureOfferCatalog.Offering(offerId, OfferCatalogFixture.aDescription(),
                FixtureOfferCatalog.SHIPS_FROM, OfferObservation.OfferState.onSale,
                List.of(OfferObservation.Stock.NotRead.notRead), FixtureOfferCatalog.Failure.serverError, 0);
    }

    /**
     * An offer the provider withdrew while still describing it — the row step 20 greys and prices, never a {@code 404}.
     *
     * @param offerId the offer the deployment seeds
     * @return the offering the adapter is seeded with
     */
    public static FixtureOfferCatalog.Offering aDescribedRemoval(String offerId) {
        return new FixtureOfferCatalog.Offering(offerId, OfferCatalogFixture.aDescription(),
                FixtureOfferCatalog.SHIPS_FROM, OfferObservation.OfferState.removed,
                List.of(OfferObservation.Stock.NotRead.notRead), FixtureOfferCatalog.Failure.none, 0);
    }
}
