package shop.shopping.offer;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Element 13 change 1: one read describes an offer, and it answers an unknown number with nothing rather than with an empty
 * object — the seam {@code browsing} implements and {@code basket} and {@code checkout} consume.
 */
class OfferContentReadTest {

    private final Map<String, OfferContent> offers = new HashMap<>();
    private final OfferContentRead read = new InMemoryOfferContentRead(offers);

    @Test
    void answersTheOfferItHolds() {
        offers.put(OfferContentFixture.OFFER_NUMBER, OfferContentFixture.anOffer());

        assertThat(read.read(OfferContentFixture.OFFER_NUMBER)).contains(OfferContentFixture.anOffer());
    }

    @Test
    void answersAnUnknownNumberWithNothing() {
        assertThat(read.read("does-not-exist")).isEmpty();
    }

    /** The fake a consuming slice uses in its own test: a map behind the port, no provider and no transaction. */
    class InMemoryOfferContentRead implements OfferContentRead {

        private final Map<String, OfferContent> offers;

        InMemoryOfferContentRead(Map<String, OfferContent> offers) {
            this.offers = offers;
        }

        @Override
        public Optional<OfferContent> read(String offerNumber) {
            return Optional.ofNullable(offers.get(offerNumber));
        }
    }
}
