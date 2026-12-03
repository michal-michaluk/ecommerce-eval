package shop.shopping.offer;

import java.util.List;

/**
 * The identity of one offer — the facts its page exists on, and the two of them a page cannot exist without (element 04 RULE-1).
 *
 * <p>{@code offerNumber} and {@code title} are required and refused when blank, which is RULE-1 made unbreakable: no number, no
 * page, and no non-empty title, no page. Every other component is the provider's to withhold — a missing brand or condition
 * renders without that block, and a missing breadcrumb is not a defect.
 *
 * <p>{@code breadcrumb} is the provider's category path in its own order and its own words, and an absent path is the same fact
 * as an empty one (element 04 case #5): the path is carried, never recomputed from a taxonomy we would have to invent.
 *
 * <p>{@code productNumber} is the catalogue's product identity, distinct from the offer's number (element 04
 * {@code identity.product_number}): the two are two facts, and this model carries what the provider states and derives neither
 * from the other. It is optional, and an offer whose provider states none renders no product number at all — a blank statement
 * is that same absence, never an empty string.
 *
 * @param offerNumber   the offer's number, the identity every read and every hand-off is matched on — never blank
 * @param productNumber the catalogue's product identity, distinct from the offer number; absent when the provider states none
 * @param title         the product title, one line on the page — never blank
 * @param brand         the brand the provider states, absent when it states none
 * @param condition     what the provider says the item is, absent when it says nothing
 * @param breadcrumb    the category path in display order, empty when the provider states none
 */
public record OfferIdentity(String offerNumber, String productNumber, String title, OfferBrand brand,
        Condition condition, List<String> breadcrumb) {

    /**
     * What the provider says the item is — the three values of the capture's {@code Stan: Nowy}
     * (element 04 {@code identity.condition}).
     *
     * <p>{@code newCondition} carries the suffix because {@code new} is a Java keyword: the KB's own word
     * ({@code NewCondition}, {@code product-detail-presentation.md:99-100}) stays readable while the adapter maps the wire's
     * {@code "new"}, {@code "used"} and {@code "refurbished"} onto these three.
     *
     * <p><strong>Deviation from element 04's row, taken deliberately:</strong> only {@code new} is a keyword, so two of the three
     * names could have matched the wire verbatim. All three carry the suffix instead, so one rule — "the KB's condition word,
     * lower-cased" — explains the whole enumeration rather than leaving two names coincidentally equal and one translated; the
     * adapter translates all three for the same reason. Element 04's row states the three values, not the identifiers a Java type
     * spells them with.
     */
    public enum Condition {
        newCondition,
        usedCondition,
        refurbishedCondition
    }

    public OfferIdentity {
        if (offerNumber == null || offerNumber.isBlank()) {
            throw new IllegalArgumentException("an offer is identified by its number and none was stated");
        }
        if (title == null || title.isBlank()) {
            throw new IllegalArgumentException("the offer " + offerNumber + " states no title");
        }
        productNumber = productNumber == null || productNumber.isBlank() ? null : productNumber;
        breadcrumb = breadcrumb == null ? List.of() : List.copyOf(breadcrumb);
    }
}
