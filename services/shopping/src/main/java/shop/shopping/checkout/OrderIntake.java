package shop.shopping.checkout;

import shop.shopping.order.Intake;
import shop.shopping.order.Order;

interface OrderIntake {

    Intake accept(Order order);
}
