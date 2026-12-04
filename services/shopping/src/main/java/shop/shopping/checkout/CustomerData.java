package shop.shopping.checkout;

import shop.shopping.customer.Contact;
import shop.shopping.customer.CustomerProfile;
import shop.shopping.order.OrderedOrder;

interface CustomerData {

    CustomerProfile getCustomerData(String customerId);

    void updateCustomerData(String customerId, Contact contact);

    void ordered(String customerId, OrderedOrder order);
}
