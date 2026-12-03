package shop.shopping.order;

import shop.shopping.customer.Address;
import shop.shopping.error.ShoppingException;

/**
 * To whom the order is invoiced: a buyer name, a tax id that may be absent, and the one address (element 06 RULE-9, RULE-10,
 * element 05 §Mapping, {@code Invoicing.java} on the receiving side).
 *
 * <p>{@code buyerName} is the recipient's company name when an invoice is wanted and the recipient's own name otherwise, because
 * fulfilment demands an invoicing block even for a consumer order (element 05 RULE-4, D12). {@code nip} is the one component of the
 * whole order that may be absent — {@code null} on a consumer order — and a blank one is refused, because blank and absent are two
 * spellings of one state and the wire has only one (RULE-9, {@code Invoicing.java:17-19}). The tax id is carried, never validated:
 * no checksum, no VAT, no invoice document (D12).
 *
 * @param buyerName the buyer the invoice is issued to, non-blank
 * @param nip       the tax id, absent on a consumer order and never blank
 * @param address   the one address, the recipient's own (element 05 RULE-6)
 */
public record OrderInvoicing(String buyerName, String nip, Address address) {

    public OrderInvoicing {
        if (buyerName == null || buyerName.isBlank()) {
            throw new ShoppingException(ShoppingException.Error.ORDER_INCOMPLETE, "invoicing.buyerName");
        }
        if (nip != null && nip.isBlank()) {
            throw new ShoppingException(ShoppingException.Error.ORDER_INCOMPLETE, "invoicing.nip");
        }
    }
}
