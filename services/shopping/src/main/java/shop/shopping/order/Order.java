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

/**
 * The order — the immutable, money-free document the checkout hands to fulfilment: what was bought, where it goes, how it is paid
 * and to whom it is invoiced (element 06 §Definition, {@code Order.java} on the receiving side).
 *
 * <p>It has <strong>no states and no mutation</strong> (RULE-2): it is created once, at the confirm that passed the guard and the
 * payment confirmation (element 03 RULE-9), and nothing edits it afterwards — an adjustment negotiated with the customer is a
 * different order with a different hash (RULE-2, {@code [SRT 107]}). It carries <strong>no money</strong> — no price, no total, no
 * currency, no difference (RULE-5, fulfilment {@code spec.md} D5) — <strong>no seller</strong> (RULE-12) and <strong>no checkout or
 * basket identity</strong> (element 06 §Field mapping): none of them is a component, so none of them can cross.
 *
 * <p><strong>Identity is content</strong> (RULE-1, DoD27). {@code orderHash} is the digest of the versioned canonical form
 * {@value #CANONICAL_FORM} over {@code placedAt}, the lines ascending by product number, the delivery, the payment and the
 * invoicing — every component length-prefixed, absent written as {@value #ABSENT}. "Ascending" is the natural order of the product
 * number as the catalogue spells it, which is the order the receiving side sorts by as well; nothing parses it into a number. The
 * four address components of each of the two addresses travel inside a record of their own ({@code delivery.address},
 * {@code invoicing.address}), because an absent delivery address must not be confusable with the address that follows it. The
 * digest is minted once by {@link #minted} together with {@code placedAt} and stored, never recomputed: a retry re-sends the frozen
 * document, so re-taking the clock or the digest would turn a safe retry into a {@code 409} (element 12 §Idempotency). Two
 * documents of equal content and equal {@code placedAt} are therefore the same order whatever checkout produced them, which is what
 * {@link #equals} answers.
 *
 * <p>The form is <em>ours</em> and deliberately independent of fulfilment's: that side re-digests the received body into its own
 * form and decides duplicates on its own digest, treating this value as the caller's claim (element 12 §{@code orderHash},
 * element 06 Q-06-1). A change to our form is {@code checkout-order/v2} and a new hash, never a silent edit.
 *
 * <p><strong>One instant, one string.</strong> {@code placedAt} is truncated to the six fractional digits {@code placed_at} holds
 * before the digest is taken, so the order in hand and the order a later read answers are the same document — never one value
 * rounded by the database (element 11 steps 16 and 18 read the same instant by two routes).
 *
 * @param orderHash the identity, minted with {@code placedAt} and never recomputed (RULE-1)
 * @param placedAt  the instant the guarded action passed, reused unchanged on every retry (RULE-11, {@code [SRT 85-91]})
 * @param lines     one line per product number, held ascending by product number (RULE-6)
 * @param delivery  the chosen method and its one destination (RULE-7, RULE-8)
 * @param payment   the confirmation's method code and nothing else (D22)
 * @param invoicing the buyer, the optional tax id and the one address (RULE-9, RULE-10)
 */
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

    /**
     * Mints the order and its identity together — the one place an {@code orderHash} is computed (RULE-1, element 12 §Idempotency).
     *
     * <p>Called by the composition with the instant the guarded action passed: the two are minted as one, because {@code placedAt}
     * is a component of the form and a re-taken clock under a stored hash is a different order nobody ordered (RULE-11). The
     * document validates its content first and digests it only then, so a null anywhere is the coded refusal RULE-4 states and
     * never a {@link NullPointerException} from inside the form.
     *
     * @param placedAt  the instant the guarded action passed
     * @param lines     the lines as composed, in any order — the document holds them ascending
     * @param delivery  the chosen method and its one destination
     * @param payment   the confirmation's method code
     * @param invoicing the buyer, the optional tax id and the one address
     * @return the document with the digest of its own content
     */
    public static Order minted(Instant placedAt, List<OrderLine> lines, OrderDelivery delivery, OrderPayment payment,
            OrderInvoicing invoicing) {
        return new Order(null, placedAt, lines, delivery, payment, invoicing);
    }

    /**
     * Two orders are the same order when their content identity agrees — equality is the hash, never a number (RULE-1, DoD27).
     *
     * @param other the value to compare with
     * @return whether both carry the same {@code orderHash}
     */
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

    /** One record: its components in their fixed order, each self-delimiting, so no content can pass for another component. */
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

    /**
     * Every part of the document that is absent, each named once — RULE-4 asks for one entry per failed part, not for the first.
     * It reads the parameters of the compact constructor and never the accessors, which are assigned only after it returns.
     */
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
