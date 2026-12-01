package shop.shopping.delivery;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import shop.shopping.offer.Availability;
import shop.shopping.handover.Handover;

/**
 * Everything element 09's decision reads — the catalogue, the content and the choice, and nothing else (element 09 §Interface,
 * D21).
 *
 * <p>{@code catalogue} is element 04's catalogue under the entries a customer may choose: the switch is read here, so a caller
 * may hand over the configured list and still get no row for a switched-off entry — it is not offered and a choice naming it is
 * answered by M1 ({@code DeliveryMethods#methods()}, RULE-7). The order is the configured order, which is the order the answer
 * keeps; an empty list is a deployment that offers nothing, never a defaulted method — the fail-closed direction (element 09
 * I11).
 *
 * <p>{@code content} is the accepted handover's selection minus its three amounts (D16): a content rule may read any member once
 * Q10 is answered, and {@code availability} never decides a verdict, because a blocked row never crosses a handover at all
 * (basket HAND-1, {@link Availability#blocksHandover()}).
 *
 * <p>{@code requested} is the customer's one choice for the whole content (D21), absent while nothing is chosen: {@code
 * location} states the destination's kind and a point id only, because an address method takes the recipient's own address at
 * composition (element 11 §2).
 *
 * @param catalogue the entries a customer may choose, in configured order, empty when the deployment offers none
 * @param content   the handover's selection minus its amounts, empty when the content is empty
 * @param requested the customer's choice, empty while none is made
 */
public record MethodRequest(List<DeliveryMethod> catalogue, List<ContentLine> content, Optional<Requested> requested) {

    public MethodRequest {
        catalogue = catalogue == null ? List.of() : List.copyOf(catalogue.stream()
                .filter(DeliveryMethod::enabled).toList());
        content = content == null ? List.of() : List.copyOf(content);
        requested = requested == null ? Optional.empty() : requested;
    }

    /**
     * The request the intake's re-validation and element 11's routes both ask for: the catalogue, a handover's selection as the
     * content, and the choice when one is held. One factory for every caller, so a member the request grows — a content fact per
     * line, for one — is spelled once (D57).
     *
     * @param catalogue the offered entries, in configured order (RULE-7)
     * @param handover  the handover whose selection is the content
     * @param requested the customer's choice, empty while none is made
     * @return the request element 09 decides
     */
    public static MethodRequest of(List<DeliveryMethod> catalogue, Handover handover, Optional<Requested> requested) {
        List<ContentLine> content = handover.selection().stream()
                .map(line -> new ContentLine(line.offerId(), line.seller(), line.quantity(), line.availability()))
                .toList();
        return new MethodRequest(catalogue, content, requested);
    }

    /**
     * Whether the catalogue offers a code — M1's question, answered by the catalogue and by nothing else (RULE-7).
     *
     * @param methodCode the opaque code the choice names (RULE-1)
     * @return true when an offered entry carries that code
     */
    public boolean offers(String methodCode) {
        return catalogue.stream().anyMatch(method -> method.code().equals(methodCode));
    }

    /**
     * The one choice a checkout carries (element 03, D21).
     *
     * @param methodCode the opaque code the customer chose (RULE-1)
     * @param location   the destination that choice names, {@code null} when the choice names none — element 09 M4's refusal
     */
    public record Requested(String methodCode, Location location) {

        public Requested {
            if (methodCode == null || methodCode.isBlank()) {
                throw new IllegalArgumentException("a delivery choice names no methodCode, so no method can be decided for it");
            }
        }

        /**
         * The choice a checkout holds as this decision's own request — its method code and its destination's kind and point id,
         * never the address, which element 09 never reads (element 11 §2).
         *
         * @param choice the one delivery of a checkout (element 03 RULE-8)
         * @return that choice as the request, and as nothing else
         */
        public static Requested of(DeliveryChoice choice) {
            boolean toAPoint = choice.goesToAPoint();
            return new Requested(choice.methodCode(), new Location(
                    toAPoint ? DeliveryMethodKind.point : DeliveryMethodKind.address,
                    toAPoint ? choice.location().pointId() : null));
        }
    }

    /**
     * Where a choice takes the parcel, in this catalogue's own vocabulary: the kind that must agree with the method's
     * {@code kind}, and the opaque point id a point method cannot be chosen without (element 04 RULE-3, RULE-4).
     *
     * @param kind    {@code point} or {@code address}, as the choice states it
     * @param pointId the opaque pick-up point, {@code null} for an address method
     */
    public record Location(DeliveryMethodKind kind, String pointId) {
    }

    /**
     * One line of the content — the handover's line minus its three amounts (D16, element 09 §Interface).
     *
     * <p>{@code contentFacts} is where a content rule is handed the facts it compares (M3, Q10): a fact the line <em>states</em>
     * travels as its key, and only a <strong>stated</strong> fact that does not hold excludes a method. A key that is absent is a
     * fact the line says nothing about, never a satisfied one — so a line stating no fact cannot trigger M3 at all, which is what
     * element 09 §Variants' "v2 is selected per line" fallback guarantees. Today every line a handover carries states none
     * ({@link #ContentLine(String, String, int, Availability)}), because no material carries a size, a weight or a category.
     *
     * @param offerId      the offer the line selected
     * @param seller       the seller the offer belongs to; irrelevant to one delivery per checkout (D21)
     * @param quantity     how many units the line carries
     * @param availability how orderable the offer was read to be; never a verdict here (element 09 §Interface)
     * @param contentFacts the content facts this line states, {@code true} for satisfied — absent for unstated
     */
    public record ContentLine(
            String offerId,
            String seller,
            int quantity,
            Availability availability,
            Map<String, Boolean> contentFacts) {

        public ContentLine {
            contentFacts = contentFacts == null ? Map.of() : Map.copyOf(contentFacts);
        }

        /**
         * A line that states no content fact — every line a handover carries until Q10 gives one (element 09 §Parameter and
         * value-object origins).
         */
        public ContentLine(String offerId, String seller, int quantity, Availability availability) {
            this(offerId, seller, quantity, availability, Map.of());
        }
    }
}
