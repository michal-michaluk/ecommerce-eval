package shop.shopping.customer;

import java.util.Optional;

public record RecipientPrefill(String name, String phone, Address address) {

    public static RecipientPrefill remembered(Recipient recipient) {
        return new RecipientPrefill(recipient.name(), recipient.phone(), recipient.address());
    }

    public static Optional<RecipientPrefill> read(CustomerProfile profile) {
        RecipientPrefill prefill = new RecipientPrefill(profile.name(), profile.phone(), profile.address());
        return prefill.statesNothing() ? Optional.empty() : Optional.of(prefill);
    }

    private boolean statesNothing() {
        return name == null && phone == null && address == null;
    }
}
