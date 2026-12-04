package shop.shopping.order;

import shop.shopping.customer.Address;
import shop.shopping.error.ShoppingException;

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
