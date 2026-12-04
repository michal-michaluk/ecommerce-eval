package shop.shopping.offer;

import java.util.Optional;

public interface OfferContentRead {

    Optional<OfferContent> read(String offerNumber) throws OfferUnreadable;
}
