package shop.shopping.offer;

public record OfferStock(int units) {

    public boolean someLeft() {
        return units > 0;
    }
}
