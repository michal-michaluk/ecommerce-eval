package shop.shopping.offer;

public enum ItemAvailability {

    available,
    outOfStock,
    unavailable;

    public boolean allowsHandOff() {
        return this == available;
    }
}
