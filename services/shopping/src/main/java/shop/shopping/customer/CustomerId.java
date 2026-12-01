package shop.shopping.customer;

import java.util.Objects;

/**
 * The customer a basket belongs to — always the identity the token carries, never a value the client sends (element 07
 * §Contract decisions).
 *
 * <p>It lives in {@code customer/} because it is the identity the basket stores and the checkout slice's own customer read
 * answers about: one spelling of one identifier, read by both slices (element 09 §Recommendations 1).
 *
 * @param value the customer's identity as the identity provider states it
 */
public record CustomerId(String value) {

    public CustomerId {
        Objects.requireNonNull(value, "value");
    }
}
