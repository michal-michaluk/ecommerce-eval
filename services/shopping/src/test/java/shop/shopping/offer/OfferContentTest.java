package shop.shopping.offer;

import java.util.List;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Element 04's rules, the six the object can enforce itself: identity is required and complete (RULE-1), a selection names one
 * value per dimension and a single-variant offer is complete without one (RULE-2), a prior price is carried only when it is a
 * reduction (RULE-3), availability offers the hand-off in one state of three (RULE-4), and the sections the provider withholds stay
 * absent instead of becoming a fabricated value (RULE-6 is the record itself).
 *
 * <p>{@link OfferContent} is built by the provider's adapter, never by a client, so a forbidden combination is refused with
 * {@link IllegalArgumentException} — the same choice {@link OfferRecord} makes — and never with the
 * service's {@code ShoppingException}, which exists for values a caller supplied (Money D48).
 */
class OfferContentTest {

    @Test
    void keepsTheCatalogueProductNumberOnlyWhenTheProviderStatesOne() {
        assertThat(OfferContentFixture.anIdentity(OfferContentFixture.OFFER_NUMBER, "75423", OfferContentFixture.TITLE)
                .productNumber()).isEqualTo("75423");
        assertThat(OfferContentFixture.anIdentity().productNumber()).isNull();
        assertThat(OfferContentFixture.anIdentity(OfferContentFixture.OFFER_NUMBER, " ", OfferContentFixture.TITLE)
                .productNumber()).isNull();
    }

    @Test
    void refusesAnOfferWithoutANumber() {
        assertThatThrownBy(() -> OfferContentFixture.anIdentity(null, OfferContentFixture.TITLE))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("number");
    }

    @Test
    void refusesAnOfferWhoseTitleIsEmpty() {
        assertThatThrownBy(() -> OfferContentFixture.anIdentity(OfferContentFixture.OFFER_NUMBER, " "))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("title");
    }

    @Test
    void keepsAPriorPriceThatIsAReduction() {
        OfferPrice price = OfferContentFixture.aPriceWithPrior(47400, 49900);

        assertThat(price.prior().amount()).isEqualTo(49900);
        assertThat(price.current().amount()).isEqualTo(47400);
    }

    @Test
    void refusesAPriorPriceThatIsNoReduction() {
        assertThatThrownBy(() -> OfferContentFixture.aPriceWithPrior(85670, 85670))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("no reduction");
        assertThatThrownBy(() -> OfferContentFixture.aPriceWithPrior(85670, 80000))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("no reduction");
    }

    @Test
    void refusesAPriorPriceWithoutACurrentPrice() {
        assertThatThrownBy(OfferContentFixture::aPriorPriceWithoutACurrentPrice)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("no current price");
    }

    @Test
    void refusesAPriorPriceInAnotherCurrency() {
        assertThatThrownBy(OfferContentFixture::aPriorPriceInAnotherCurrency)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("one currency");
    }

    @Test
    void givesTheCompanyBadgeToACompanySellerOnly() {
        assertThat(OfferContentFixture.aSeller().getsCompanyBadge()).isTrue();
        assertThat(OfferContentFixture.aPrivateSeller().getsCompanyBadge()).isFalse();
    }

    @Test
    void refusesASelectionThatNamesNoValue() {
        assertThatThrownBy(() -> OfferContentFixture.aSelection(List.of(OfferContentFixture.COLOR),
                List.of(OfferContentFixture.COLOR)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("<dimension>#<value>");
    }

    @Test
    void refusesTwoValuesOfOneDimension() {
        String color = OfferContentFixture.COLOR;

        assertThatThrownBy(() -> OfferContentFixture.aSelection(List.of(color), List.of(color + "#1", color + "#2")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("two selected values");
    }

    @Test
    void refusesASelectionOfADimensionTheOfferDoesNotCarry() {
        assertThatThrownBy(() -> OfferContentFixture.aSelection(List.of(OfferContentFixture.COLOR),
                List.of(OfferContentFixture.PORTS + "#5")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("does not carry");
    }

    @Test
    void refusesADimensionTheOfferListsTwice() {
        assertThatThrownBy(() -> OfferContentFixture.aSelection(
                List.of(OfferContentFixture.COLOR, OfferContentFixture.COLOR), List.of()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("listed once");
    }

    @Test
    void countsAFullySelectedOfferAsComplete() {
        assertThat(OfferContentFixture.twoDimensions().complete()).isTrue();
    }

    @Test
    void countsAnOpenDimensionAsIncomplete() {
        OfferVariants open = OfferContentFixture.aSelection(List.of(OfferContentFixture.COLOR, OfferContentFixture.PORTS),
                List.of(OfferContentFixture.COLOR + "#1"));

        assertThat(open.complete()).isFalse();
    }

    @Test
    void countsASingleVariantOfferAsCompleteWithNoDimensions() {
        OfferVariants single = OfferVariants.singleVariant();

        assertThat(single.complete()).isTrue();
        assertThat(single.attributes()).isEmpty();
        assertThat(single.selected()).isEmpty();
        assertThat(single.offered()).isNull();
    }

    @Test
    void offersTheHandOffInOneAvailabilityStateOnly() {
        assertThat(ItemAvailability.available.allowsHandOff()).isTrue();
        assertThat(ItemAvailability.outOfStock.allowsHandOff()).isFalse();
        assertThat(ItemAvailability.unavailable.allowsHandOff()).isFalse();
    }

    @Test
    void keepsTheGoldensOutOfStockOfferAsAWholeObject() {
        OfferContent offer = OfferContentFixture.anOfferThatCannotBeSold();

        assertThat(offer.availability()).isEqualTo(ItemAvailability.outOfStock);
        assertThat(offer.variants().complete()).isTrue();
        assertThat(offer.price().current().amount()).isEqualTo(19990);
        assertThat(offer.stock().someLeft()).isFalse();
    }

    @Test
    void readsAStockCountBelowZeroAsNoneLeft() {
        assertThat(new OfferStock(-1).someLeft()).isFalse();
        assertThat(new OfferStock(0).someLeft()).isFalse();
        assertThat(new OfferStock(9).someLeft()).isTrue();
    }

    @Test
    void keepsTheProvidersSectionsWhenItStatesThem() {
        OfferContent offer = OfferContentFixture.anOffer();

        assertThat(offer.media()).hasSize(2);
        assertThat(offer.parameters()).hasSize(2);
        assertThat(offer.otherSellers().offerCount()).isEqualTo(71);
        assertThat(offer.returns().days()).isEqualTo(30);
    }

    @Test
    void keepsTheTwoBoughtCountersAsTwoFacts() {
        OfferContent offer = OfferContentFixture.anOffer();

        assertThat(offer.boughtProduct()).isEqualTo(160);
        assertThat(offer.boughtOffer()).isEqualTo(128);
    }
}
