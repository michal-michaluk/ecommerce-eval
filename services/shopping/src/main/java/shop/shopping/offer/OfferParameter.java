package shop.shopping.offer;

public record OfferParameter(String name, String value) {

    public OfferParameter {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("a parameter row is named and none was stated");
        }
        if (value == null) {
            throw new IllegalArgumentException("the parameter " + name + " states no value");
        }
    }
}
