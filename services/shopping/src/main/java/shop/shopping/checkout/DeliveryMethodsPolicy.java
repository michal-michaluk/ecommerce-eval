package shop.shopping.checkout;

import shop.shopping.delivery.MethodRequest;
import shop.shopping.delivery.MethodVerdicts;

interface DeliveryMethodsPolicy {

    MethodVerdicts decide(MethodRequest request);
}
