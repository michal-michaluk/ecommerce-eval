package shop.shopping.offer;

import java.util.List;
import java.util.Objects;

/**
 * One offer as the provider states it, whole — the single offer read of this context (element 04, element 13 RULE-1).
 *
 * <p>It is an immutable projection with no lifecycle: every change is a new object handed in by the next read, and nothing in a
 * page writes back to it (element 04 RULE-6). The provider answers it whole (element 09 RULE-1), so the sections are components of
 * one object rather than parts the caller assembles — and a section the provider does not send is absent, never fabricated.
 *
 * <p><strong>Two availability facts, kept apart.</strong> {@link #availability()} is the closed three-state vocabulary the page
 * carries, {@link #stock()} is the warehouse's count for the basket's availability decision, and the provider object is the
 * superset that holds both (D25, element 09 RULE-7). No view type may re-export the count: the PDP wire carries the state and
 * never a number, because a count on the page is the {@code z N sztuk} D9 forbids and a quantity capped by stock is a reservation
 * no read may take (basket R6). This record is the read; the answer element 12 sends is a view type built from it and from element
 * 06's sentence — {@code availability} plus the date, and no {@code stock} component — the way the basket's own
 * {@code AvailabilityView} already answers a page with a state and no count.
 *
 * <p><strong>What is required and what is not.</strong> {@code identity} and {@code availability} are always stated — no number, no
 * page (RULE-1) and no state, no hand-off decision (RULE-4) — and {@code variants} is always stated too, because a provider that
 * sends no variant block answers a single-variant offer (RULE-2) and the adapter builds {@link OfferVariants#singleVariant()} for
 * it: a page always has a selection, complete or not. Everything else is the provider's to withhold: {@code price} because an
 * offer may legally carry none, {@code stock} because the warehouse may not have answered, and the remaining sections because
 * they render when present.
 *
 * <p><strong>The two bought counters are two facts.</strong> {@code boughtProduct} is the capture's {@code 160 osób kupiło} beside
 * the rating and {@code boughtOffer} its {@code 128 osób kupiło tę ofertę} in the price panel. Neither is derived from the other
 * and no component merges them (element 03 RULE-4).
 *
 * <p><strong>What it does not own.</strong> No date: the delivery sentence is element 06's, computed by element 07, and the page
 * object that pairs the two is element 12's. No result item, facet or ordering (element 05), no basket and no reservation
 * (element 15).
 *
 * @param identity      the offer's number, title, brand, condition and breadcrumb — required (RULE-1)
 * @param variants      the dimensions and the current selection — required, a single-variant offer when there is nothing to choose
 * @param price         the current amount, a prior one only when it is a reduction, and a badge; absent when unpriced
 * @param availability  whether the hand-off is offered — required, three states only (D9)
 * @param stock         the warehouse's count, the provider's own {@code stock{units}}; read by no production code while the basket
 *                      keeps its own offer read (spec C14), absent when the warehouse did not answer, and never a component of
 *                      anything a page receives (D25)
 * @param seller        who sells it; absent when the provider states no seller
 * @param fulfilment    the warehouse and custom-order flag the estimate needs; absent when the provider states neither
 * @param media         the pictures in display order, the first being the main image
 * @param parameters    the parameter table rows in the provider's order
 * @param ratings       the rating counters; absent when the provider states none
 * @param otherSellers  the other sellers of the same product; absent when the provider states none
 * @param returns       the return terms; absent when the provider states none
 * @param boughtProduct how many customers bought the product, as stated
 * @param boughtOffer   how many customers bought this offer, as stated — never the same number as {@code boughtProduct}
 */
public record OfferContent(
        OfferIdentity identity,
        OfferVariants variants,
        OfferPrice price,
        ItemAvailability availability,
        OfferStock stock,
        OfferSeller seller,
        OfferFulfilment fulfilment,
        List<OfferMedia> media,
        List<OfferParameter> parameters,
        OfferRatings ratings,
        OfferOtherSellers otherSellers,
        OfferReturns returns,
        Integer boughtProduct,
        Integer boughtOffer) {

    public OfferContent {
        Objects.requireNonNull(identity, "identity");
        Objects.requireNonNull(variants, "variants");
        Objects.requireNonNull(availability, "availability");
        media = media == null ? List.of() : List.copyOf(media);
        parameters = parameters == null ? List.of() : List.copyOf(parameters);
        ensureBoughtCountsAreCounts(boughtProduct, boughtOffer);
    }

    private static void ensureBoughtCountsAreCounts(Integer boughtProduct, Integer boughtOffer) {
        if (boughtProduct != null && boughtProduct < 0) {
            throw new IllegalArgumentException("a bought count cannot be negative, got " + boughtProduct);
        }
        if (boughtOffer != null && boughtOffer < 0) {
            throw new IllegalArgumentException("a bought count cannot be negative, got " + boughtOffer);
        }
    }
}
