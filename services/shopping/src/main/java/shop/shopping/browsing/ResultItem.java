package shop.shopping.browsing;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

import shop.shopping.money.Money;
import shop.shopping.offer.ItemAvailability;

/**
 * One row of a listing — a product, not an offer: which offer it links to, its place on the page, its concise title, the photo, the
 * hint that other options exist, its price and its availability, plus the two counts that keep a second seller and a variant
 * dimension on this row instead of beside it (RULE-4, RULE-6).
 *
 * <p><strong>A row is a link.</strong> {@code offerNumber} is the identity element 03 is read by, because element 01 RULE-4 makes
 * every offer tile an anchor to that page and a row that had lost its number could not be one. It is not one of RULE-4's must-shows
 * — it is never displayed — but it is mandatory all the same, and the provider states it on every offer it sends.
 *
 * <p><strong>The four must-shows, and an honest answer when one is absent.</strong> RULE-4 asks a row for a concise title, a photo,
 * an indication of other options and a price. The title is mandatory — a row without one is not a row — while the other three are
 * facts the provider may or may not state, so they are absent rather than made up, and {@link #missing()} names which of them the row
 * does not have. An absent fact and a stated {@code false} are one answer there: RULE-4 asks for a photo, and a row the provider
 * states has none is a row without a photo. {@link #complete()} is that list being empty — the row a listing is supposed to publish,
 * and the one fact element 02's result row needs before it prints anything.
 *
 * <p><strong>Ratings are observed and not carried.</strong> The capture shows a rating and a "N osób kupiło ostatnio" line, but no
 * golden states either, so their wire shape would be invented here (the same reason the result-set read maps no such
 * key). They arrive with the provider contract that states them, not before it.
 *
 * <p><strong>One row per product, never one per seller or per variant.</strong> {@code sellers} is how many offers of this product the
 * listing counts — four sellers of one charger are one row saying {@code zobacz 4 oferty}, not four rows — and {@code variants} is how
 * many variants the product carries, which is why fourteen variants are also one row ({@link #affordance()}, RULE-6, element 02
 * RULE-3). Both are counts of the row's own product: neither is derived here, and neither changes how many rows a page holds.
 *
 * <p><strong>What the provider's page does not state is absent, not zero.</strong> Element 09's result-set items carry an offer
 * number, a title, a price and an availability, and nothing else, so a row composed from that page reports {@code photo} and
 * {@code other_options} as missing and shows no offer affordance. That is the truth about this deployment, and it is visible here
 * instead of being papered over with a {@code false} that reads like a fact.
 *
 * @param offerNumber     the offer this row links to, mandatory and never displayed (element 01 RULE-4)
 * @param position        the row's place on the page, counted from 1 — element 05's own numbering of the provider's order
 * @param title           the concise title the row shows, mandatory
 * @param photo           whether the row shows a photo, absent when the provider states none
 * @param otherOptions    whether the row hints that other options of the same product exist, absent when the provider states none
 * @param price           the offer's amount, absent when the provider states none
 * @param availability    whether the row's offer may be handed to the basket, absent when the provider states no state
 * @param sellers         how many offers of this product the listing counts, absent when it states none — one row either way
 * @param variants        how many variants the product carries, absent when the listing states none — one row either way
 */
record ResultItem(
        String offerNumber,
        int position,
        String title,
        Boolean photo,
        Boolean otherOptions,
        Money price,
        ItemAvailability availability,
        Integer sellers,
        Integer variants) {

    /** The must-shows of RULE-4 a row may lack, named as the answer names them. */
    enum Missing {

        photo,

        other_options,

        price
    }

    private static final String VARIANTS = "dostępne warianty";

    private static final String OFFERS = "zobacz %d %s";

    private static final String SEPARATOR = " · ";

    ResultItem {
        Objects.requireNonNull(offerNumber, "offerNumber");
        if (offerNumber.isBlank()) {
            throw new IllegalArgumentException("a row links to an offer, so its number is never blank");
        }
        if (position < 1) {
            throw new IllegalArgumentException("a row is placed on its page from 1, got " + position);
        }
        Objects.requireNonNull(title, "title");
        if (title.isBlank()) {
            throw new IllegalArgumentException("a row shows a concise title, so it is never blank");
        }
        if (sellers != null && sellers < 1) {
            throw new IllegalArgumentException("a product has at least one offer, got sellers " + sellers);
        }
        if (variants != null && variants < 1) {
            throw new IllegalArgumentException("a product carries at least one variant, got variants " + variants);
        }
    }

    /**
     * Which of RULE-4's must-shows this row does not have, in the order the rule names them.
     *
     * @return the absent must-shows, empty for a complete row
     */
    List<Missing> missing() {
        List<Missing> missing = new ArrayList<>(Missing.values().length);
        if (!shown(photo)) {
            missing.add(Missing.photo);
        }
        if (!shown(otherOptions)) {
            missing.add(Missing.other_options);
        }
        if (price == null) {
            missing.add(Missing.price);
        }
        return List.copyOf(missing);
    }

    /**
     * Whether the row carries all four must-shows of RULE-4 — the title it cannot exist without and the three above.
     *
     * @return true when nothing is missing
     */
    boolean complete() {
        return missing().isEmpty();
    }

    /**
     * What the row says about the offers and variants of its own product, under the one listing it sits in (RULE-6, element 02
     * RULE-3): {@code zobacz 4 oferty} when four offers sell it, {@code dostępne warianty} when it has variants to choose from, and
     * both joined the way element 02 prints them.
     *
     * <p>It answers {@code null} when there is nothing to say — one seller of a product with no variants is the plain row, and
     * nothing is the capture's own absent label there. The numbers are the listing's: this type counts nothing.
     *
     * @return the affordance this row shows, absent when it shows none
     */
    String affordance() {
        List<String> parts = Stream.of(variantsLabel(), offersLabel()).filter(Objects::nonNull).toList();
        return parts.isEmpty() ? null : String.join(SEPARATOR, parts);
    }

    private String variantsLabel() {
        return variants != null && variants > 1 ? VARIANTS : null;
    }

    private String offersLabel() {
        return sellers != null && sellers > 1 ? OFFERS.formatted(sellers, offersWord(sellers)) : null;
    }

    /** The capture shows {@code zobacz 4 oferty}; the count is the provider's, so the word agrees with the number it follows. */
    private static String offersWord(int sellers) {
        int last = sellers % 10;
        return last >= 2 && last <= 4 && sellers / 10 % 10 != 1 ? "oferty" : "ofert";
    }

    private static boolean shown(Boolean stated) {
        return stated != null && stated;
    }
}
