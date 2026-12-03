/**
 * The browsing slice — the third vertical slice of this context, and the owner of the three read surfaces (D6, D11).
 *
 * <p>It serves what the customer reads before anything is bought: the category listing ({@code GET /catalog/{categoryId}},
 * element 10), the query results ({@code GET /search}, element 11) and the offer page ({@code GET /offers/{offerNumber}},
 * element 12), each rendering one object — the {@code ResultSet} of element 05 for the two list surfaces, and element 04's offer
 * content together with element 06's quoted ETA for the page, in one answer because a second call for the date is the defect
 * element 12 RULE-1 names. It reads the simulated provider through its own adapters (element 09) and reaches the shared model
 * packages — {@code offer}, {@code delivery}, {@code money} and {@code error} — and no other slice: it writes nothing, creates no
 * basket (D28) and reserves no stock (basket R6).
 *
 * <p>Every type a slice owns is package-private ({@code structure.slice-package-private}), so widening one is the boundary breach
 * the compiler would not catch, and the ArchUnit split keeps this slice closed against the basket and the checkout in both
 * directions (DoD25). The service's {@code Clock} bean and its one security matrix stay the service's: the slice adds neither
 * (element 14 RULE-5), and its three routes' {@code SCOPE_customer} matchers belong to {@code AppConfiguration} with the rest of
 * them.
 */
package shop.shopping.browsing;
