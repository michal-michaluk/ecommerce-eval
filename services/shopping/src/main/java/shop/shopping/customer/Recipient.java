package shop.shopping.customer;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import shop.shopping.error.ShoppingException;

/**
 * The recipient of the parcel — who receives it and, behind a flag, who the buyer is (element 05, D14): one name, one phone and
 * one {@link Address}, replaced whole by every edit and reused on the next visit through the
 * {@code LastRecipientStore} of the customer (RULE-1).
 *
 * <p>It never travels in the handover, so a newer revision never touches it (RULE-7, D24), and it is the checkout's own data —
 * the CRM is one source of a prefill, never the owner (D11). Its receiver name and phone reach the order only as the consumer's
 * {@code buyerName}; fulfilment's delivery and invoicing carry no phone and no flag (element 06 §Mapping).
 *
 * @param name       the consignee, verbatim
 * @param phone      how the receiver is reached, verbatim — no normalisation, no country-code guess, no digit count (RULE-3)
 * @param address    the one address that serves delivery and invoicing (RULE-6)
 * @param invoicing  whether a document is wanted and, then, the buyer's name and tax id (RULE-4, RULE-5)
 */
public record Recipient(String name, String phone, Address address, Invoicing invoicing) {

    public Recipient {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(phone, "phone");
        Objects.requireNonNull(address, "address");
        Objects.requireNonNull(invoicing, "invoicing");
    }

    /**
     * The invoicing half of the recipient — the {@code invoice} block of element 11 §3, carrying the page's checkbox as
     * {@code needed} (element 05's {@code invoice}, element 10's {@code invoicing.needed}).
     *
     * <p>Two rules and no third. With the flag off both company fields are <em>absent</em>, and a payload that still carries
     * them is tolerated and ignored rather than refused — the customer stated no invoice, so nothing about the data is
     * incomplete (RULE-4). With the flag on both are required: an invoice request without a buyer name or a tax id asks us to
     * print a document we cannot print, which is the one case this value refuses, with the error code the write route answers
     * {@code 422} with (RULE-5, element 11 §3). Its {@code reasons[]} markers and its {@code missing[]} payload paths are the
     * two lists the refusal carries, so the same strings reach the wire the client branches on and the field it repairs.
     *
     * @param needed    the page's checkbox
     * @param buyerName the company the invoice is issued to, absent unless {@code needed}
     * @param nip       the tax id, absent unless {@code needed} — no checksum, no VAT (D12)
     */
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

        /** Whether the order carries a tax id — the only component of it that may be absent (element 06 RULE-9). */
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
