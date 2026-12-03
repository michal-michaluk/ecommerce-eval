package shop.shopping.money;

import java.util.Objects;

/**
 * The four amounts of element 04 as they cross: what the selection is worth, the catalog discounts of the same rows reported
 * beside it and never subtracted twice, one delivery rate per seller shipment, and the sum of the two.
 *
 * <p>It lives in {@code money/} because every component of it is an amount and both slices read it: the basket composes it and
 * the checkout slice prices the handover against it (element 09 §Recommendations 1).
 *
 * <p>{@code delivery} is named as the API names it (element 09 §Contract) although element 04 calls the calculation's own answer
 * {@code deliveryValue}: a payload a client reads uses the vocabulary a client reads.
 *
 * @param productValue      the selected rows, each at its quantity
 * @param discountValue     the catalog discounts of the same rows, of kind {@code discount}
 * @param delivery          one rate per seller shipment with at least one selected row
 * @param totalWithDelivery the product value plus the delivery
 */
public record Totals(
        Money productValue,
        Money discountValue,
        Money delivery,
        Money totalWithDelivery) {

    public Totals {
        Objects.requireNonNull(productValue, "productValue");
        Objects.requireNonNull(discountValue, "discountValue");
        Objects.requireNonNull(delivery, "delivery");
        Objects.requireNonNull(totalWithDelivery, "totalWithDelivery");
    }
}
