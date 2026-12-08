package shop.shopping.customer;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import shop.shopping.error.ShoppingException;

public record Recipient(String name, String phone, Address address, Invoicing invoicing) {

    public Recipient {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(phone, "phone");
        Objects.requireNonNull(address, "address");
        Objects.requireNonNull(invoicing, "invoicing");
    }

    public record Invoicing(boolean needed, String buyerName, String nip) {

        private static final String BUYER_NAME_MISSING = "INVOICING_BUYER_NAME_MISSING";

        private static final String NIP_MISSING = "INVOICING_NIP_MISSING";

        private static final String BUYER_NAME_PATH = "invoice.buyerName";

        private static final String NIP_PATH = "invoice.nip";

        public Invoicing {
            if (!needed) {
                buyerName = null;
                nip = null;
            } else {
                ensureTheBuyerIsNamed(buyerName, nip);
            }
        }

        public boolean isInvoiced() {
            return needed;
        }

        private static void ensureTheBuyerIsNamed(String buyerName, String nip) {
            List<String> reasons = new ArrayList<>();
            List<String> missing = new ArrayList<>();
            if (isBlank(buyerName)) {
                reasons.add(BUYER_NAME_MISSING);
                missing.add(BUYER_NAME_PATH);
            }
            if (isBlank(nip)) {
                reasons.add(NIP_MISSING);
                missing.add(NIP_PATH);
            }
            if (!missing.isEmpty()) {
                throw new ShoppingException(ShoppingException.Error.INVOICING_DATA_INCOMPLETE, reasons, missing);
            }
        }

        private static boolean isBlank(String value) {
            return value == null || value.isBlank();
        }
    }
}
