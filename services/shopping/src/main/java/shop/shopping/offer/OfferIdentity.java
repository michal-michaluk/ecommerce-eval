package shop.shopping.offer;

import java.util.List;

public record OfferIdentity(String offerNumber, String productNumber, String title, OfferBrand brand,
        Condition condition, List<String> breadcrumb) {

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
