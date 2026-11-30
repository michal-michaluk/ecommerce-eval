package shop.shopping.checkout;

/**
 * Which way one part of the difference moved (element 08 §Output, RULE-6): cheaper than the handover, dearer than it, or the same.
 *
 * <p>The direction exists because {@link shop.shopping.kernel.Money} has no negative state — a subtraction that would go
 * negative is refused — so a re-pricing that reported "−11,95 zł" would have to violate the money type to do it. The sign becomes
 * this enum and the amount stays a non-negative {@code Money}; the direction is decided in fine units, never on rounded values, so
 * a {@code dearer} answer never appears beside a {@code 0,00 zł} amount by accident (RULE-7).
 */
enum DifferenceDirection {
    cheaper,
    dearer,
    same
}
