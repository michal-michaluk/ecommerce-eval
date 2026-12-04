package shop.shopping.order;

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
