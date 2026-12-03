package shop.shopping.offer;

import java.math.BigDecimal;
import java.util.List;

import shop.shopping.money.Money;

/**
 * The capture's offer — offer {@code 17215270927}, element 04's {@code example object} — element 09's two offer goldens, and the
 * adjustments element 04's rule cases need.
 *
 * <p>It is the one place a wide constructor is called, so a test states a case in business terms instead of a fourteen-argument
 * {@code new} ({@code test.new-needs-factory}). Provenance is stated per factory: {@link #anOffer()} and the identity, variant and
 * price factories carry the element 04 prove document's literals; {@link #anOfferThatCannotBeSold()} carries element 09 step 2's
 * golden verbatim; the provider sections ({@link #media()}, {@link #parameters()}, {@link #aRatings()}, {@link #theOtherSellers()},
 * {@link #aReturnsBlock()}) are element 03's rendered blocks, because no golden states them; {@link #aSelection} computes its count
 * from the dimensions it is given, since a case about a selection is not a case about {@code offered}.
 */
public class OfferContentFixture {

    public static final String OFFER_NUMBER = "17215270927";
    public static final String TITLE = "UGREEN Hub Adapter Stacja Revodok USB-C Do 3xUSB USB-C HDMI 4K 30Hz PD 100W";
    public static final String PLN = "PLN";
    public static final String COLOR = "Kolor/Wzór";
    public static final String PORTS = "Liczba portów";

    private OfferContentFixture() {
    }

    public static OfferContent anOffer() {
        return anOffer(twoDimensions());
    }

    public static OfferContent anOffer(OfferVariants variants) {
        return new OfferContent(anIdentity(), variants, aPrice(), ItemAvailability.available, new OfferStock(9), aSeller(),
                new OfferFulfilment("WAW-1", false), media(), parameters(), aRatings(), theOtherSellers(), aReturnsBlock(),
                160, 128);
    }

    /**
     * Element 09 step 2's out-of-stock golden, field for field: identity with a number and a title only, a price, no variant block,
     * a seller, a warehouse and no stock left.
     */
    public static OfferContent anOfferThatCannotBeSold() {
        return new OfferContent(aSparseIdentity("OUT-0001", "seeded out-of-stock offer"), OfferVariants.singleVariant(),
                new OfferPrice(pln(19990), null, null), ItemAvailability.outOfStock, new OfferStock(0), aSeededSeller(),
                new OfferFulfilment("WAW-1", false), List.of(), List.of(), null, null, null, null, null);
    }

    public static OfferIdentity anIdentity() {
        return anIdentity(OFFER_NUMBER, TITLE);
    }

    public static OfferIdentity anIdentity(String offerNumber, String title) {
        return anIdentity(offerNumber, null, title);
    }

    /** An identity stating the catalogue's product identity beside the offer's (element 04 {@code identity.product_number}). */
    public static OfferIdentity anIdentity(String offerNumber, String productNumber, String title) {
        return new OfferIdentity(offerNumber, productNumber, title, new OfferBrand("UGREEN", false),
                OfferIdentity.Condition.newCondition, breadcrumb());
    }

    /** An identity that states nothing beyond what a page cannot exist without (element 04 RULE-1). */
    public static OfferIdentity aSparseIdentity(String offerNumber, String title) {
        return new OfferIdentity(offerNumber, null, title, null, null, null);
    }

    public static OfferVariants twoDimensions() {
        return new OfferVariants(List.of(COLOR, PORTS), List.of(COLOR + "#1", PORTS + "#5"), 14);
    }

    public static OfferVariants aSelection(List<String> attributes, List<String> selected) {
        return new OfferVariants(attributes, selected, Math.max(attributes.size() * 7, 1));
    }

    public static OfferPrice aPrice() {
        return new OfferPrice(pln(85670), null, "SMART");
    }

    public static OfferPrice aPriceWithPrior(long current, long prior) {
        return new OfferPrice(pln(current), pln(prior), "SMART");
    }

    public static OfferPrice aPriorPriceWithoutACurrentPrice() {
        return new OfferPrice(null, pln(49900), null);
    }

    public static OfferPrice aPriorPriceInAnotherCurrency() {
        return new OfferPrice(pln(47400), new Money(49900, "EUR"), null);
    }

    public static OfferSeller aSeller() {
        return new OfferSeller("Oficjalny sklep UGREEN", OfferSeller.AccountType.company, "99,5");
    }

    public static OfferSeller aPrivateSeller() {
        return new OfferSeller("mophie 3-in-1", OfferSeller.AccountType.privateSeller, null);
    }

    private static OfferSeller aSeededSeller() {
        return new OfferSeller("seeded seller", OfferSeller.AccountType.company, null);
    }

    public static OfferRatings aRatings() {
        return new OfferRatings(new BigDecimal("4.87"), 5, 79, 21);
    }

    public static OfferOtherSellers theOtherSellers() {
        return new OfferOtherSellers(71, pln(81000), pln(75900), "1 dzień");
    }

    public static OfferReturns aReturnsBlock() {
        return new OfferReturns(30, true, List.of("Allegro Smart!"));
    }

    public static List<OfferMedia> media() {
        return List.of(new OfferMedia("https://assets.example/hub-1.jpg"),
                new OfferMedia("https://assets.example/hub-2.jpg"));
    }

    public static List<OfferParameter> parameters() {
        return List.of(new OfferParameter("Liczba portów USB-C", "1"), new OfferParameter("Maksymalna moc", "100 W"));
    }

    private static List<String> breadcrumb() {
        return List.of("Allegro", "Elektronika", "Komputery", "Urządzenia sieciowe", "Huby USB");
    }

    private static Money pln(long amount) {
        return new Money(amount, PLN);
    }
}
