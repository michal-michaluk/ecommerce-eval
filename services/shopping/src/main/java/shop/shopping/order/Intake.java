package shop.shopping.order;

/**
 * Fulfilment's answer to an accepted order: the processing it opened, the state that processing is in, and whether this call
 * created it (element 12 §Answers, fulfilment RULE-4).
 *
 * <p>{@code state} is fulfilment's own word — {@code pending} on the {@code 201} that created the processing and on the
 * {@code 200} that replayed a stored {@code orderHash} alike — carried <strong>verbatim</strong> and never re-mapped, so a state
 * this slice never enumerates cannot be invented here. {@code duplicate} is the one fact this side reads from the answer's
 * status and not from its body: {@code false} for the {@code 201}, {@code true} for the {@code 200}, which is what the
 * customer's notice renders (element 02 VIEW-24) and what the checkout stores as no column of its own (element 15).
 *
 * @param processingId fulfilment's reference, {@code OP-} and its own sequence, carried verbatim
 * @param state        fulfilment's own state name, {@code pending} in this increment
 * @param duplicate    whether the order already existed, {@code false} for a processing this call created
 */
public record Intake(String processingId, String state, boolean duplicate) {
}
