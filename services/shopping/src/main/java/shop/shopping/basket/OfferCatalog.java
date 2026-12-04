package shop.shopping.basket;

import java.util.List;
import java.util.Optional;

import shop.shopping.offer.OfferFulfilment;
import shop.shopping.offer.OfferRecord;

interface OfferCatalog {

    List<OfferRecord> read(List<String> offerIds);

    Optional<OfferFulfilment> fulfilmentOf(String offerId);
}
