/**
 * The checkout slice — the second vertical slice of this context, and the owner of the checkout process (element 03).
 *
 * <p>It implements the whole page's write model and the decisions behind it: the accepted handover and the closed lifecycle
 * {@code open → confirmed → ordered} with its single back-edge (element 03), the recipient and its invoicing half (element 05),
 * the delivery catalogue and its policy (elements 04 and 09), the re-pricing and the difference (08), the guard (10), the payment
 * confirmation (07), the order it freezes and hands to fulfilment (06), the CRM read and its best-effort write (13) and the offer
 * read the re-pricing needs (14) — behind the HTTP contract of element 11. Today the aggregate and its two stores are here; the
 * calculations, the adapters and the routes arrive element by element.
 *
 * <p>Nothing here is reached from the basket: the only way in is a handover, in process, through the {@code handover}'s
 * {@code CheckoutHandovers}, and the only way out is the {@code BasketArchive} port the basket slice implements (D23). It reads
 * the shared model packages — {@code handover}, {@code money}, {@code order}, {@code customer}, {@code payment}, {@code offer},
 * {@code delivery} and {@code error} — and it never sees a basket type: the basket slice is package-private and the ArchUnit split
 * keeps this slice closed in both directions (DoD25).
 *
 * <p>Every type a slice owns is package-private ({@code structure.slice-package-private}), so widening one is the boundary breach
 * the compiler would not catch. The store of the last used recipient is keyed by the customer and written only by the
 * {@code ordered} transition, in its transaction, so a released checkout leaves no recipient behind (D42, D38).
 */
package shop.shopping.checkout;
