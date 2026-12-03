package shop.shopping.browsing;

import java.util.List;

import shop.shopping.money.Money;
import shop.shopping.offer.ItemAvailability;

/**
 * The page of facts one result-set route answered, mapped strictly and before element 05 derives anything from it: what was asked
 * ({@code query}), how many the set counts ({@code total}), which page was answered ({@code page}), how it was sorted
 * ({@code sort}), the facet counts, and the offers on the page.
 *
 * <p><strong>It states facts and no part of the answer.</strong> There is no page size, no page count and no state here, because the
 * provider states none of them (element 09 RULE-6): {@code page_size}, {@code pages}, the four {@link ResultSetState} values and the
 * fallback of an unknown sort key are element 05's and are derived in {@link ResultSetComposition} on every answer.
 *
 * <p><strong>It lives in the model, not in the adapter that maps it.</strong> These six facts were nested in the provider's read
 * adapter until element 05 needed to compose an answer from them; a composition is model code, so keeping them there would have made a
 * model class name an adapter — the inverse of the direction {@code ArchitectureDescription.modelDependencies} intends. The adapter
 * still owns the wire and its strict mapping; it hands the facts over in the model's own words, the way {@code ProviderOfferClient}
 * hands an {@code OfferContent} over.
 *
 * @param query  the query the provider echoed, absent for a category listing
 * @param total  how many offers the set holds, the provider's own count
 * @param page   the page the provider answered, as it numbers it — not the page the answer is about
 * @param sort   the sort the provider applied, as it names it — not the order the answer applies
 * @param facets the facet counts of the set, each the provider's own number
 * @param offers the offers on this page, in the provider's order
 */
record ListedPage(String query, int total, int page, String sort, List<Facet> facets, List<Offer> offers) {

    ListedPage {
        facets = facets == null ? List.of() : List.copyOf(facets);
        offers = offers == null ? List.of() : List.copyOf(offers);
    }

    /**
     * One offer as the page states it — what a result row renders, before element 05 gives it a position and keeps it to one row per
     * product.
     *
     * @param offerNumber  the identity the offer page is read by — the row's link to element 03 (element 01 RULE-4)
     * @param title        the concise title the row shows
     * @param price        the amount as element 04 carries it, absent when the provider states none
     * @param availability whether the hand-off is offered, absent when the provider states no state for an offer
     */
    record Offer(String offerNumber, String title, Money price, ItemAvailability availability) {
    }
}
