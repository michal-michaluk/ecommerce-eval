package shop.shopping.browsing;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonProperty;

import shop.shopping.error.ShoppingException;
import shop.shopping.money.Money;
import shop.shopping.offer.ItemAvailability;

record ResultSetView(
        String query,
        int total,
        int page,
        @JsonProperty("page_size") int pageSize,
        int pages,
        SortKey sort,
        List<FacetView> facets,
        List<AppliedView> applied,
        List<ItemView> items,
        @JsonProperty("item_count") int itemCount,
        ResultSetState state) {

    static ResultSetView of(ResultSet answer) {
        if (answer.state().refused()) {
            throw refusalOf(answer);
        }
        return new ResultSetView(answer.query(), answer.total(), answer.page(), answer.pageSize(), answer.pages(),
                answer.sort(), facetsOf(answer.facets()), appliedOf(answer.applied()), itemsOf(answer.items()),
                answer.itemCount(), answer.state());
    }

    private static ShoppingException refusalOf(ResultSet answer) {
        return answer.state() == ResultSetState.refused_page_out_of_range
                ? new ShoppingException(ShoppingException.Error.PAGE_OUT_OF_RANGE, answer.page(), answer.pages())
                : new ShoppingException(ShoppingException.Error.NO_RESULTS, appliedOf(answer.applied()));
    }

    private static List<FacetView> facetsOf(List<Facet> facets) {
        return facets.stream().map(FacetView::of).toList();
    }

    private static List<AppliedView> appliedOf(List<AppliedFacet> applied) {
        return applied.stream().map(AppliedView::of).toList();
    }

    private static List<ItemView> itemsOf(List<ResultItem> items) {
        return items.stream().map(ItemView::of).toList();
    }

    record FacetView(String group, String value, int count) {

        static FacetView of(Facet facet) {
            return new FacetView(facet.group(), facet.value(), facet.count());
        }
    }

    record AppliedView(String group, String value) {

        static AppliedView of(AppliedFacet applied) {
            return new AppliedView(applied.group(), applied.value());
        }
    }

    record ItemView(
            @JsonProperty("offer_number") String offerNumber,
            int position,
            String title,
            Boolean photo,
            @JsonProperty("other_options") Boolean otherOptions,
            Money price,
            ItemAvailability availability,
            Integer sellers,
            Integer variants) {

        static ItemView of(ResultItem item) {
            return new ItemView(item.offerNumber(), item.position(), item.title(), item.photo(), item.otherOptions(),
                    item.price(), item.availability(), item.sellers(), item.variants());
        }
    }
}
