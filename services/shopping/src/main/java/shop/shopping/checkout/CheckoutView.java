package shop.shopping.checkout;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;
import java.util.List;

import shop.shopping.customer.Address;
import shop.shopping.customer.Recipient;
import shop.shopping.customer.RecipientPrefill;
import shop.shopping.delivery.DeliveryMethodKind;
import shop.shopping.money.Money;
import shop.shopping.money.Totals;
import shop.shopping.order.OrderLocation;

/**
 * The one wire shape of element 11 §1: the whole checkout in one answer, so the page renders from a single payload instead of
 * merging its own optimistic state (element 11 Recommendation 2, basket 07 §Read shape).
 *
 * <p><strong>Each block is the type that already owns it.</strong> {@code lines[]} is element 08's {@link RepricedLine}, whose ten
 * components are exactly the wire's and whose {@code state} is its own {@code repriced | stale | unavailable}; {@code
 * repricedTotals} is element 08's {@link Totals}, never the handover's, and {@code difference} is its {@link Difference}
 * projected into the one shape the wire reduces to two fields ({@link DifferenceView}) — the client greys what is stale and re-decides
 * nothing (element 08 RULE-2, element 03 RULE-5). {@code order} is the frozen order
 * reference element 02's card renders, and it is <strong>explicitly {@code null} while {@code open}</strong>, as {@code paidTotal},
 * {@code delivery} and {@code recipient} are: an absent key never means "not chosen" (fulfillment 11 §Snapshot null policy).
 *
 * <p><strong>Nothing here decides.</strong> {@code deliveryOptions[]} pairs element 04's configured entries with element 09's
 * verdicts flattened to {@code feasible} + {@code reason}, {@code guard} is element 10's verdict flattened to {@code ready},
 * {@code reasons[]} and {@code missing[]}, and this record only carries them — it computes no amount, no feasibility and no
 * verdict (D16, D27, D37).
 *
 * @param basketId        the key the client calls by; one checkout per basket, ever (RULE-1, basket D32)
 * @param checkoutId      the identity element 02's {@code Numer zamówienia} renders, answered here and never by the basket (D41)
 * @param state           {@code open}, {@code confirmed} or {@code ordered} — the closed set, no fourth (RULE-13, D25)
 * @param revision        the revision of the handover it holds, which a confirm must name (RULE-3, element 11 §4)
 * @param currency        the one currency every amount below is in (RULE-6)
 * @param lines           element 08's per-line answer, one row per handover row in its order
 * @param repricedTotals  element 08's four amounts, never the handover's (D16)
 * @param paidTotal       the amount actually charged — {@code null} while {@code open}, the confirmation's answer from
 *                        {@code confirmed} on, stored at the freeze so a read after a restart answers it (D28, element 07)
 * @param order           the frozen order reference, {@code null} exactly while {@code open} (RULE-13, D35)
 * @param difference      element 08's three signed movements against the handover, rendered in the wire's two-field amount —
 *                        shown, never refused on (basket D31, element 11 §Money on the wire)
 * @param deliveryOptions element 04's enabled entries in configured order, each with element 09's verdict
 * @param delivery        element 03's frozen choice, {@code null} until chosen (D21)
 * @param recipient       the stored recipient, and while none is stored the prefill of element 05 RULE-1 — {@code null} only when
 *                        there is nothing to prefill (element 05 RULE-8, D14)
 * @param guard           element 10's verdict, computed on every read while {@code open} and never stored (D27)
 */
record CheckoutView(
        String basketId,
        String checkoutId,
        CheckoutState state,
        long revision,
        String currency,
        List<RepricedLine> lines,
        Totals repricedTotals,
        Money paidTotal,
        OrderView order,
        DifferenceView difference,
        List<DeliveryOptionView> deliveryOptions,
        DeliveryView delivery,
        RecipientView recipient,
        GuardView guard) {

    /**
     * Element 08's three movements as element 11 §1 renders them: a direction and a <strong>two-field</strong> amount, because a
     * {@code difference} is the one place the wire drops the {@code kind} its {@link Money} carries — {@code direction} already states
     * the sign, and an amount never goes negative (basket D34, element 08 RULE-6).
     *
     * <p>This projection exists here, in the wire model, and not in element 08: the calculation owns the arithmetic and its
     * {@code Money} pair, the transport owns the shape a client reads, and {@code BasketErrorAdvice} renders the very same record on
     * {@code 422 PRICE_CHANGED} because it serialises whatever the refusal carries.
     *
     * @param productValue      how far the rows moved against the handover
     * @param delivery          how far the delivery moved against the handover's own rate
     * @param totalWithDelivery how far the total moved against the handover's own total
     */
    record DifferenceView(MovementView productValue, MovementView delivery, MovementView totalWithDelivery) {

        static DifferenceView of(Difference difference) {
            return new DifferenceView(MovementView.of(difference.productValue()),
                    MovementView.of(difference.delivery()), MovementView.of(difference.totalWithDelivery()));
        }
    }

    /**
     * One part of a difference on the wire: which way it moved and by how much, the amount in the currency and the fine unit alone.
     *
     * @param direction {@code cheaper}, {@code dearer} or {@code same} — the sign, since an amount never goes negative
     * @param amount    the distance between the two, two fields and no {@code kind}
     */
    record MovementView(DifferenceDirection direction, Amount amount) {

        static MovementView of(Difference.Movement movement) {
            return new MovementView(movement.direction(),
                    new Amount(movement.amount().amount(), movement.amount().currency()));
        }
    }

    /**
     * An amount in the wire's two fields — the currency and the integer fine unit, exactly as element 11 §Money on the wire fixes it
     * for the one shape that carries no kind.
     *
     * @param amount   the amount in units of 10^-(decimals+1), non-negative
     * @param currency the checkout's one currency, an ISO-4217 code
     */
    record Amount(long amount, String currency) {
    }

    /**
     * The order reference element 02's card renders, read from the columns the freeze wrote and never recomputed (D35).
     *
     * @param orderHash   the composed order's identity, {@code sha256:} and hex, minted with {@code placedAt} (element 06 RULE-1)
     * @param placedAt    the instant the guarded action passed, never re-taken (RULE-11, RULE-12)
     * @param fulfilment  fulfilment's own answer, always nested and never absent (element 12 §Answers)
     */
    record OrderView(String orderHash, Instant placedAt, FulfilmentView fulfilment) {
    }

    /**
     * Fulfilment's reference and its own state, plus the duplicate notice — both members {@code null} while {@code confirmed}
     * because the order is frozen but nothing accepted it yet (D38, element 12 RULE-4).
     *
     * @param processingId fulfilment's reference, {@code OP-} and its own sequence, carried verbatim
     * @param state        fulfilment's own state name, never remapped onto the checkout's three
     * @param duplicate    {@code false} on every read: a read replays nothing, and {@code true} only in §4's {@code 200} answer
     */
    record FulfilmentView(String processingId, String state, boolean duplicate) {
    }

    /**
     * One configured delivery entry with element 09's verdict beside it: the client greys the row and states the reason, and
     * re-derives nothing (basket 07 §Read shape).
     *
     * @param methodCode element 04's opaque, stable code (RULE-1)
     * @param name       the display text of the row
     * @param kind       {@code point} or {@code address} — configuration vocabulary, never echoed into a choice (RULE-3)
     * @param price      the amount charged, the only one that reaches {@code repricedTotals.delivery} (RULE-2)
     * @param listPrice  the amount the page strikes out, {@code null} on an entry carrying no strike (D32)
     * @param promise    the configured delivery wording, verbatim (RULE-6)
     * @param feasible   element 09's verdict: whether this method can carry this content to this destination
     * @param reason     element 09's reason code, {@code null} exactly when feasible
     */
    record DeliveryOptionView(String methodCode, String name, DeliveryMethodKind kind, Money price, Money listPrice,
            String promise, boolean feasible, String reason) {
    }

    /**
     * Element 03's frozen choice: the method, the price it is charged at and the one destination it goes to (D21).
     *
     * @param methodCode the code the customer chose, copied verbatim
     * @param price      the amount the checkout charges for it, copied at the choice and never re-read (D16)
     * @param location   the one destination, of the kind the method requires
     */
    record DeliveryView(String methodCode, Money price, LocationView location) {
    }

    /**
     * Where the parcel goes, in fulfilment's two names with <strong>exactly one payload</strong> — {@code pointId} for a point,
     * {@code address} for an address, the other member <em>absent</em> rather than null (element 06 RULE-7, fulfilment's
     * {@code DeliveryLocation}, element 11 §2).
     *
     * <p>This is the one place the explicit-null convention of §1 does not apply. That convention exists so an absent <em>block</em>
     * never means "not chosen"; here the pair is one value of two shapes, and writing the unused member as {@code null} would state a
     * second fact about a destination — the same reasoning that makes the order's own location omit it (element 12 §What we send).
     *
     * @param kind    {@code PICKUP_POINT} or {@code ADDRESS}, the pair fulfilment enumerates
     * @param pointId the pick-up point, present exactly when the kind is {@code PICKUP_POINT}
     * @param address the postal address, present exactly when the kind is {@code ADDRESS}
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record LocationView(OrderLocation.Kind kind, String pointId, Address address) {
    }

    /**
     * Element 11 §3's body as the checkout holds it: the same four address components and the same paths {@code missing[]} names
     * (D37, D40).
     *
     * <p><strong>While nothing is stored, this renders the prefill and not a stored value.</strong> Element 05 RULE-1's read-time
     * prefill fills the block the customer is about to edit, so a component the prefill's source did not state is {@code null} here
     * and stays absent — the block is a form, not a saved fact (RULE-8). A stored recipient is never rendered through the prefill:
     * it always answers whole.
     *
     * @param name    the consignee, verbatim
     * @param phone   how the receiver is reached, verbatim — no format check (rule 3)
     * @param address the one address that serves delivery and invoicing (rule 6)
     * @param invoice whether a document is wanted and, then, the buyer's name and tax id (D12)
     */
    record RecipientView(String name, String phone, Address address, InvoicingView invoice) {

        static RecipientView of(Recipient recipient) {
            return new RecipientView(recipient.name(), recipient.phone(), recipient.address(), invoicingOf(recipient));
        }

        /**
         * The prefill of a checkout that stores no recipient. Its invoice half is always off: the store does keep the placed
         * order's `invoicing`, but the flag is the customer's statement about <em>that</em> order and a tax id is never reused,
         * so a prefill shows none of it and the customer states it again (element 05 RULE-4, Q-05-2).
         */
        static RecipientView of(RecipientPrefill prefill) {
            return new RecipientView(prefill.name(), prefill.phone(), prefill.address(), new InvoicingView(false, null, null));
        }

        private static InvoicingView invoicingOf(Recipient recipient) {
            return new InvoicingView(recipient.invoicing().needed(), recipient.invoicing().buyerName(),
                    recipient.invoicing().nip());
        }
    }

    /**
     * The invoice half of §3, exactly as the customer stated it: with the flag off both company fields are {@code null} (rule 4).
     *
     * @param needed    the page's checkbox — one fact under three names across the slice (Q24)
     * @param buyerName the company the invoice is issued to, {@code null} unless {@code needed}
     * @param nip       the tax id, {@code null} unless {@code needed} — no checksum, no VAT (D12)
     */
    record InvoicingView(boolean needed, String buyerName, String nip) {
    }

    /**
     * Element 10's verdict flattened: {@code ready} and the two lists a client branches on, always present (D37).
     *
     * @param ready   whether every applicable condition of C1–C5 was satisfied — {@code true} for any state that holds an order
     * @param reasons element 10's codes in C1 → C5 order, each at most once, empty when nothing refused
     * @param missing the payload paths of the absent components behind C3 and C4, empty when only C1, C2 or C5 refused
     */
    record GuardView(boolean ready, List<String> reasons, List<String> missing) {
    }

    /**
     * Element 11 §4's success body: the confirmation page's whole content, answered {@code 201} when this call created the order
     * and {@code 200} when it was already there (element 02 VIEW-18…VIEW-24).
     *
     * @param basketId   the key the client calls by
     * @param checkoutId the {@code Numer zamówienia} the page renders (VIEW-19)
     * @param state       {@code ordered} — an accepting answer exists only then (VIEW-17, D25)
     * @param order       the frozen order reference, fulfilment's block included
     */
    record Confirmation(String basketId, String checkoutId, CheckoutState state, OrderView order) {
    }
}
