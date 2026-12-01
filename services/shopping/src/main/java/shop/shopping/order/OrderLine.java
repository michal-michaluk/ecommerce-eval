package shop.shopping.order;

import shop.shopping.error.ShoppingException;

/**
 * One line of the order: what was bought, how many and under which catalogue title (element 06 §Instance A,
 * {@code OrderLine.java:14-24} on the receiving side).
 *
 * <p>No price, no discount and no line total — the order carries no money at all (RULE-5, fulfilment {@code spec.md} D5), so a
 * line states exactly the three facts fulfilment re-reads to fulfil it. {@code productNumber} and {@code name} are the offer read's
 * own answer (element 14, D39), never a re-derivation, and {@code quantity} is the handover's integer as it crossed: the checkout
 * never re-quantifies (element 06 §Field mapping).
 *
 * <p>A blank identifier or a quantity below one is {@code ORDER_INCOMPLETE} (RULE-6): element 10 C5 and the handover's own
 * filtering refuse such a line before composition, so a reached one is our defect and never a customer's answer.
 *
 * @param productNumber the catalogue's product identifier, non-blank, the line's identity and its sort key
 * @param name          the catalogue title, non-blank
 * @param quantity      how many units were bought, at least one
 */
public record OrderLine(String productNumber, String name, int quantity) {

    public OrderLine {
        if (productNumber == null || productNumber.isBlank()) {
            throw new ShoppingException(ShoppingException.Error.ORDER_INCOMPLETE, "lines.productNumber");
        }
        if (name == null || name.isBlank()) {
            throw new ShoppingException(ShoppingException.Error.ORDER_INCOMPLETE, "lines.name");
        }
        if (quantity < 1) {
            throw new ShoppingException(ShoppingException.Error.ORDER_INCOMPLETE, "lines.quantity");
        }
    }
}
