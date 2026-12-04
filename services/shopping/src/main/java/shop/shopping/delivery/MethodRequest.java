package shop.shopping.delivery;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import shop.shopping.offer.Availability;
import shop.shopping.handover.Handover;

public record MethodRequest(List<DeliveryMethod> catalogue, List<ContentLine> content, Optional<Requested> requested) {

    public MethodRequest {
        catalogue = catalogue == null ? List.of() : List.copyOf(catalogue.stream()
                .filter(DeliveryMethod::enabled).toList());
        content = content == null ? List.of() : List.copyOf(content);
        requested = requested == null ? Optional.empty() : requested;
    }

    public static MethodRequest of(List<DeliveryMethod> catalogue, Handover handover, Optional<Requested> requested) {
        List<ContentLine> content = handover.selection().stream()
                .map(line -> new ContentLine(line.offerId(), line.seller(), line.quantity(), line.availability()))
                .toList();
        return new MethodRequest(catalogue, content, requested);
    }

    public boolean offers(String methodCode) {
        return catalogue.stream().anyMatch(method -> method.code().equals(methodCode));
    }

    public record Requested(String methodCode, Location location) {

        public Requested {
            if (methodCode == null || methodCode.isBlank()) {
                throw new IllegalArgumentException("a delivery choice names no methodCode, so no method can be decided for it");
            }
        }

        public static Requested of(DeliveryChoice choice) {
            boolean toAPoint = choice.goesToAPoint();
            return new Requested(choice.methodCode(), new Location(
                    toAPoint ? DeliveryMethodKind.point : DeliveryMethodKind.address,
                    toAPoint ? choice.location().pointId() : null));
        }
    }

    public record Location(DeliveryMethodKind kind, String pointId) {
    }

    public record ContentLine(
            String offerId,
            String seller,
            int quantity,
            Availability availability,
            Map<String, Boolean> contentFacts) {

        public ContentLine {
            contentFacts = contentFacts == null ? Map.of() : Map.copyOf(contentFacts);
        }

        public ContentLine(String offerId, String seller, int quantity, Availability availability) {
            this(offerId, seller, quantity, availability, Map.of());
        }
    }
}
