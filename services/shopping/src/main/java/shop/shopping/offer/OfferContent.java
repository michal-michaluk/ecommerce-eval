package shop.shopping.offer;

import java.util.List;
import java.util.Objects;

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
