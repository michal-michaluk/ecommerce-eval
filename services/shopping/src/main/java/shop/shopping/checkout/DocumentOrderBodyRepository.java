package shop.shopping.checkout;

import shop.shopping.order.Order;
import shop.shopping.tools.JsonConfiguration;

/**
 * The adapter of the order document {@link CheckoutProcess} carries: the frozen {@link Order} as the text the row stores in
 * {@code order_body}, and that text back as the same order (element 03 RULE-12, element 15 §Change list, element 11 §4 step 6).
 *
 * <p><strong>Symmetric, so a retry re-sends the same body.</strong> A {@code confirmed} checkout replays step 6 with the stored
 * text and composes nothing new (RULE-12, element 12 §Idempotency): the order read back here carries the same {@code orderHash} and
 * {@code placedAt} it was frozen with, so fulfilment digests an identical body and answers {@code 200 duplicate} when the first
 * call landed. Re-composing would re-take the clock and mint another {@code orderHash}, which is the second order D13 forbids.
 *
 * <p>It uses the service's existing Jackson configuration — the one that already serialises the stored {@code Handover} and
 * re-serialises this very column on the way out ({@link shop.shopping.tools.JsonConfiguration}) — so the stored document and the
 * re-sent body are produced by one writer and nothing is formatted twice. The conversion lives in this adapter and not in the
 * model because a model type may name no serialiser at all ({@code structure.slice-model-is-plain-java}), and the aggregate
 * carries the text, never the mapper.
 */
final class DocumentOrderBodyRepository {

    private DocumentOrderBodyRepository() {
    }

    /**
     * The frozen order as the document the row stores.
     *
     * @param order the composed order, with the {@code orderHash} and {@code placedAt} it was minted with
     * @return the order's JSON, stored as {@code order_body} and re-sent byte-identically on every retry
     */
    static String stored(Order order) {
        return JsonConfiguration.OBJECT_MAPPER.writeValueAsString(order);
    }

    /**
     * The order a {@code confirmed} checkout froze, read back for the re-send.
     *
     * @param body the stored document, never re-composed and never re-dated
     * @return the same order, its identity included
     */
    static Order read(String body) {
        return JsonConfiguration.OBJECT_MAPPER.readValue(body, Order.class);
    }
}
