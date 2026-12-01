package shop.shopping.order;

/**
 * Element 13 §{@code OrderedOrder} — {@code lines[]}: what was bought, as the catalogue's product number and the quantity.
 *
 * <p>No price and no name travel with it: names live in the catalogue and prices in checkout, so a line states the two facts the
 * CRM cannot get from anywhere else and nothing that would become a second price authority (element 13 §{@code OrderedOrder}).
 * The plan's OUT list names the five port types; this record is element 13's own {@code lines[]} row and lives beside them because
 * no other file may own a type of this slice.
 *
 * @param productNumber the catalogue's product identifier
 * @param quantity      how many were bought, at least one
 */
public record OrderedLine(String productNumber, int quantity) {

    public OrderedLine {
        if (productNumber == null || productNumber.isBlank()) {
            throw new IllegalArgumentException("an ordered line states no productNumber");
        }
        if (quantity < 1) {
            throw new IllegalArgumentException("the ordered line of " + productNumber + " states quantity " + quantity);
        }
    }
}
