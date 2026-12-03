package shop.shopping.handover;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import shop.shopping.money.Totals;
import shop.shopping.tools.JsonConfiguration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static shop.shopping.handover.HandoverFixture.BASKET_ID;
import static shop.shopping.handover.HandoverFixture.CUSTOMER_ID;
import static shop.shopping.handover.HandoverFixture.THE_DAY_IT_ARRIVES;
import static shop.shopping.handover.HandoverFixture.aDiscountedLine;
import static shop.shopping.handover.HandoverFixture.aHandover;
import static shop.shopping.handover.HandoverFixture.aHandoverAnsweredWith;
import static shop.shopping.handover.HandoverFixture.aLine;
import static shop.shopping.handover.HandoverFixture.aLineOf;
import static shop.shopping.handover.HandoverFixture.aSecondLine;
import static shop.shopping.handover.HandoverFixture.aDeliveryEstimateArrivingOn;
import static shop.shopping.handover.HandoverFixture.theTotalsOfOneItem;
import static shop.shopping.handover.HandoverFixture.totalsOf;

/**
 * D41/D51/D64: the content digest is the identity of what a client sees — the rows and the totals — so a moved row, discount,
 * customer or delivery rate answers another digest, while the values derived from the identity itself (revision, instant) and
 * the clock-derived delivery estimates stay out of it, or a repeat could never be recognised.
 *
 * <p>It also holds the one shape a stored document may arrive in: the JSONB row this service wrote for itself before the payload
 * carried per-shipment answers is read as "no answer recorded", never as a failure of the checkout it belongs to.
 */
class HandoverTest {

    @Test
    void answersTheSameDigestForTheSamePayload() {
        assertThat(contentDigestOf(List.of(aLine()), theTotalsOfOneItem()))
                .isEqualTo(contentDigestOf(List.of(aLine()), theTotalsOfOneItem()));
    }

    @Test
    void answersAnotherDigestWhenTheTotalsMoved() {
        assertThat(contentDigestOf(List.of(aLine()), totalsOf(HandoverFixture.PRODUCT_VALUE, 0, 12_340)))
                .isNotEqualTo(contentDigestOf(List.of(aLine()), theTotalsOfOneItem()));
    }

    @Test
    void answersTheSameDigestWhenOnlyTheDeliveryEstimateMoved() {
        Handover beforeMidnight = aHandover(3);
        Handover afterMidnight = aHandoverAnsweredWith(
                aDeliveryEstimateArrivingOn(THE_DAY_IT_ARRIVES.plusDays(3)), 3);

        assertThat(afterMidnight.deliveryEstimates()).isNotEqualTo(beforeMidnight.deliveryEstimates());
        assertThat(afterMidnight.contentDigest()).isEqualTo(beforeMidnight.contentDigest());
    }

    @Test
    void readsAStoredDocumentThatCarriesNoDeliveryEstimateAtAll() {
        Handover read = JsonConfiguration.OBJECT_MAPPER.readValue(OLD_DOCUMENT.formatted(
                Handover.contentDigestOf("B-7f3a", "C-42", List.of(), theTotalsOfOneItem())), Handover.class);

        assertThat(read.deliveryEstimates()).isEmpty();
        assertThat(read.contentDigest()).isEqualTo(Handover.contentDigestOf("B-7f3a", "C-42", List.of(),
                theTotalsOfOneItem()));
    }

    @Test
    void answersAnotherDigestWhenARowMoved() {
        assertThat(contentDigestOf(List.of(aLineOf(HandoverFixture.OFFER_ID, 2)), theTotalsOfOneItem()))
                .isNotEqualTo(contentDigestOf(List.of(aLine()), theTotalsOfOneItem()));
    }

    @Test
    void answersAnotherDigestWhenTheDiscountMoved() {
        assertThat(contentDigestOf(List.of(aDiscountedLine()), theTotalsOfOneItem()))
                .isNotEqualTo(contentDigestOf(List.of(aLine()), theTotalsOfOneItem()));
    }

    @Test
    void answersAnotherDigestForAnotherCustomer() {
        assertThat(Handover.contentDigestOf(BASKET_ID, "C-another", List.of(aLine()), theTotalsOfOneItem()))
                .isNotEqualTo(contentDigestOf(List.of(aLine()), theTotalsOfOneItem()));
    }

    @Test
    void answersTheSameDigestWhateverOrderTheRowsArriveIn() {
        List<Handover.Line> asTheBasketHoldsThem = List.of(aLine(), aSecondLine());

        assertThat(contentDigestOf(List.of(aSecondLine(), aLine()), theTotalsOfOneItem()))
                .isEqualTo(contentDigestOf(asTheBasketHoldsThem, theTotalsOfOneItem()));
    }

    @Test
    void refusesADigestThatIsNotTheDigestOfItsOwnContent() {
        assertThatThrownBy(() -> HandoverFixture.aHandoverWith(BASKET_ID, 3, "sha256:not-the-content"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private static String contentDigestOf(List<Handover.Line> selection, Totals totals) {
        return Handover.contentDigestOf(BASKET_ID, CUSTOMER_ID, selection, totals);
    }

    /** The row this service stored before the payload carried per-shipment answers — an unknown field the mapper ignores, and none it reads. */
    private static final String OLD_DOCUMENT = """
            {
              "handoverId": "B-7f3a",
              "basketId": "B-7f3a",
              "customerId": "C-42",
              "currency": "PLN",
              "revision": 3,
              "createdAt": "2026-11-26T10:00:00Z",
              "contentDigest": "%s",
              "selection": [],
              "totals": {
                "productValue": { "amount": 99890, "currency": "PLN", "kind": "charge" },
                "discountValue": { "amount": 0, "currency": "PLN", "kind": "discount" },
                "delivery": { "amount": 9990, "currency": "PLN", "kind": "charge" },
                "totalWithDelivery": { "amount": 109880, "currency": "PLN", "kind": "charge" }
              },
              "deliveryEstimate": { "kind": "estimate", "from": "2026-11-28", "to": "2026-11-30", "source": "configured" }
            }
            """;
}
