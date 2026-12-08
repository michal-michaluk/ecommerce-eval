package shop.fulfillment.kernel;

import lombok.Builder;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;
import java.util.Set;

@Builder
public record Order(
        String orderHash,
        Instant placedAt,
        List<OrderLine> lines,
        Delivery delivery,
        Payment payment,
        Invoicing invoicing) {

    private static final String CANONICAL_FORM = "shop.fulfillment.order/v1";
    private static final String DIGEST_ALGORITHM = "SHA-256";
    private static final String DIGEST_PREFIX = "sha256:";
    private static final String ABSENT = "-";

    public Order {
        List<String> missing = new ArrayList<>();
        addIfMissing(missing, orderHash == null || orderHash.isBlank(), "orderHash");
        addIfMissing(missing, placedAt == null, "placedAt");
        addIfMissing(missing, lines == null || lines.isEmpty(), "lines");
        addIfMissing(missing, delivery == null, "delivery");
        addIfMissing(missing, payment == null, "payment");
        addIfMissing(missing, invoicing == null, "invoicing");
        ensureNothingIsMissing(missing);
        lines = List.copyOf(lines.stream().sorted(Comparator.comparing(OrderLine::productNumber)).toList());
        ensureLinesAreDistinct(lines);
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof Order order && Objects.equals(orderHash, order.orderHash);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(orderHash);
    }

    public String canonicalDigest() {
        try {
            MessageDigest sha256 = MessageDigest.getInstance(DIGEST_ALGORITHM);
            return DIGEST_PREFIX + HexFormat.of().formatHex(sha256.digest(canonicalForm().getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(DIGEST_ALGORITHM + " is a digest every Java runtime carries", impossible);
        }
    }

    private String canonicalForm() {
        StringBuilder canonical = new StringBuilder(record("form", CANONICAL_FORM));
        canonical.append(record("placedAt", placedAt.toString()));
        lines.forEach(line -> canonical.append(record("line", line.productNumber(), line.name(),
                Integer.toString(line.quantity()))));
        canonical.append(record("delivery", delivery.methodCode(), delivery.location().kind().name(),
                delivery.location().pointId()));
        canonical.append(address("delivery.address", delivery.location().address()));
        canonical.append(record("payment", payment.methodCode()));
        canonical.append(record("invoicing", invoicing.buyerName(), invoicing.nip()));
        canonical.append(address("invoicing.address", invoicing.address()));
        return canonical.toString();
    }

    private static String record(String... components) {
        return String.join("", Arrays.stream(components)
                .map(component -> component == null ? ABSENT : component.length() + ":" + component)
                .toList());
    }

    private static String address(String name, Address address) {
        return address == null
                ? record(name, null, null, null, null)
                : record(name, address.street(), address.city(), address.postalCode(), address.country());
    }

    private static void ensureNothingIsMissing(List<String> missing) {
        if (!missing.isEmpty()) {
            throw new FulfillmentException(FulfillmentException.Error.ORDER_INCOMPLETE, missing);
        }
    }

    private static void addIfMissing(List<String> missing, boolean absent, String name) {
        if (absent) {
            missing.add(name);
        }
    }

    private static void ensureLinesAreDistinct(List<OrderLine> lines) {
        Set<String> products = new HashSet<>();
        for (OrderLine line : lines) {
            if (!products.add(line.productNumber())) {
                throw new FulfillmentException(
                        FulfillmentException.Error.ORDER_LINE_DUPLICATE, line.productNumber());
            }
        }
    }
}
