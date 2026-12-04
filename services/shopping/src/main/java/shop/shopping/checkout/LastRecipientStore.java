package shop.shopping.checkout;

import java.util.Optional;

import shop.shopping.customer.Recipient;

interface LastRecipientStore {

    Optional<Recipient> recipientOf(String customerId);

    void remember(String customerId, Recipient recipient);
}
