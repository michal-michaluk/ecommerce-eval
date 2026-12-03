package shop.shopping.offer;

/**
 * The brand an offer states and whether the provider verified it — element 04 {@code identity.brand}.
 *
 * <p>{@code name} is absent when the provider named no brand, never blank: a stated name and no name are the two facts, and a
 * blank one would render an empty label as if a brand existed.
 *
 * <p>{@code verified} is a {@link Boolean} for one reason: absent means the provider did not say. {@code false} is a statement
 * — <em>not verified</em> — and never "unknown" (element 04, {@code identity.brand.verified}), so the null-safe read is
 * {@code verified != null && verified} and there is no derived method to mistake for the component the wire carries.
 *
 * @param name     the brand as the provider names it, absent when it names none
 * @param verified whether the provider verified the brand; absent when it did not say, {@code false} when it said no
 */
public record OfferBrand(String name, Boolean verified) {

    public OfferBrand {
        if (name != null && name.isBlank()) {
            throw new IllegalArgumentException("a brand name is stated or absent, never blank");
        }
    }
}
