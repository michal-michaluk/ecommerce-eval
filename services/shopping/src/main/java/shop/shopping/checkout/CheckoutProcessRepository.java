package shop.shopping.checkout;

import java.util.Optional;

/**
 * The one secondary port of the slice: the adapter rehydrates a {@link CheckoutProcessEditor} and saves it back, whichever
 * storage shape it uses ({@code persistence-adapters.md}).
 *
 * <p>It is keyed by {@code basketId} and not by {@code checkoutId}, because one checkout exists per basket for ever and the
 * client addresses nothing by the minted id (RULE-1, element 11 §Route table). No query is added here for a later element: every
 * read the contract answers starts from the basket, and the one write that is not a command — the freeze, the acceptance and
 * the release — is a {@link #save} of the same aggregate.
 */
interface CheckoutProcessRepository {

    Optional<CheckoutProcessEditor> get(String basketId);

    void save(CheckoutProcessEditor checkout);
}
