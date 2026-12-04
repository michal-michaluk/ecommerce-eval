package shop.shopping.order;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Stream;

import shop.shopping.customer.Address;
import shop.shopping.error.ShoppingException;

public record Order(
        String orderHash,
        Instant placedAt,
        List<OrderLine> lines,
        OrderDelivery delivery,
        OrderPayment payment,
        OrderInvoicing invoicing) {

    private static final String CANONICAL_FORM = "checkout-order/v1";

    private static final String DIGEST_ALGORITHM = "SHA-256";

    private static final String DIGEST_PREFIX = "sha256:";

    private static final String ABSENT = "-";

    public Order {
        List<String> missing = missingPartsOf(placedAt, lines, delivery, payment, invoicing);
        if (orderHash != null && orderHash.isBlank()) {
            missing.add("orderHash");
        }
        ensureNothingIsMissing(missing);
        placedAt = placedAt.truncatedTo(ChronoUnit.MICROS);
        lines = List.copyOf(ascendingAndOnePerProduct(lines));
        orderHash = orderHash == null ? digestOf(placedAt, lines, delivery, payment, invoicing) : orderHash;
    }

    public static Order minted(Instant placedAt, List<OrderLine> lines, OrderDelivery delivery, OrderPayment payment,
            OrderInvoicing invoicing) {
        return new Order(null, placedAt, lines, delivery, payment, invoicing);
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof Order order && Objects.equals(orderHash, order.orderHash);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(orderHash);
    }

    private static String digestOf(Instant placedAt, List<OrderLine> lines, OrderDelivery delivery,
            OrderPayment payment, OrderInvoicing invoicing) {
        try {
            MessageDigest sha256 = MessageDigest.getInstance(DIGEST_ALGORITHM);
            byte[] digest = sha256.digest(
                    canonicalFormOf(placedAt, lines, delivery, payment, invoicing).getBytes(StandardCharsets.UTF_8));
            return DIGEST_PREFIX + HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(DIGEST_ALGORITHM + " is a digest every Java runtime carries", impossible);
        }
    }

    private static String canonicalFormOf(Instant placedAt, List<OrderLine> lines, OrderDelivery delivery,
            OrderPayment payment, OrderInvoicing invoicing) {
        StringBuilder canonical = new StringBuilder(record("form", CANONICAL_FORM));
        canonical.append(record("placedAt", placedAt.toString()));
        lines.stream().sorted(byProductNumber())
                .forEach(line -> canonical.append(record("line", line.productNumber(), line.name(),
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
        return String.join("", Stream.of(components)
                .map(component -> component == null ? ABSENT : component.length() + ":" + component)
                .toList());
    }

    private static String address(String name, Address address) {
        return address == null
                ? record(name, null, null, null, null)
                : record(name, address.street(), address.city(), address.postalCode(), address.country());
    }

    private static Comparator<OrderLine> byProductNumber() {
        return Comparator.comparing(OrderLine::productNumber);
    }

    private static List<OrderLine> ascendingAndOnePerProduct(List<OrderLine> lines) {
        List<OrderLine> ascending = lines.stream().sorted(byProductNumber()).toList();
        Set<String> productNumbers = new HashSet<>();
        for (OrderLine line : ascending) {
            if (!productNumbers.add(line.productNumber())) {
                throw new ShoppingException(ShoppingException.Error.ORDER_LINE_DUPLICATE, line.productNumber());
            }
        }
        return ascending;
    }

    private static List<String> missingPartsOf(Instant placedAt, List<OrderLine> lines, OrderDelivery delivery,
            OrderPayment payment, OrderInvoicing invoicing) {
        List<String> missing = new ArrayList<>();
        addIf(missing, placedAt == null, "placedAt");
        addIf(missing, lines == null || lines.isEmpty(), "lines");
        addIf(missing, delivery == null, "delivery");
        addIf(missing, payment == null, "payment");
        addIf(missing, invoicing == null, "invoicing");
        if (delivery != null && delivery.location().address() != null) {
            addMissingComponents(missing, delivery.location().address(), "delivery.location.address");
        }
        if (invoicing != null) {
            addMissingComponents(missing, invoicing.address(), "invoicing.address");
        }
        return missing;
    }

    private static void addMissingComponents(List<String> missing, Address address, String path) {
        addIf(missing, address == null, path);
        if (address != null) {
            addIf(missing, isBlank(address.street()), path + ".street");
            addIf(missing, isBlank(address.city()), path + ".city");
            addIf(missing, isBlank(address.postalCode()), path + ".postalCode");
            addIf(missing, isBlank(address.country()), path + ".country");
        }
    }

    private static void addIf(List<String> missing, boolean absent, String path) {
        if (absent) {
            missing.add(path);
        }
    }

    private static void ensureNothingIsMissing(List<String> missing) {
        if (!missing.isEmpty()) {
            throw new ShoppingException(ShoppingException.Error.ORDER_INCOMPLETE, List.copyOf(missing));
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
