package shop.shopping.browsing;

import java.util.List;

import shop.shopping.money.Money;
import shop.shopping.offer.ItemAvailability;

record ListedPage(String query, int total, int page, String sort, List<Facet> facets, List<Offer> offers) {

    ListedPage {
        facets = facets == null ? List.of() : List.copyOf(facets);
        offers = offers == null ? List.of() : List.copyOf(offers);
    }

    record Offer(String offerNumber, String title, Money price, ItemAvailability availability) {
    }
}
