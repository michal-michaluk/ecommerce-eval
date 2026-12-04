package shop.shopping.checkout;

import shop.shopping.payment.PaymentConfirmation;
import shop.shopping.payment.PaymentRequest;

interface PaymentConfirmations {

    PaymentConfirmation confirm(PaymentRequest request);
}
