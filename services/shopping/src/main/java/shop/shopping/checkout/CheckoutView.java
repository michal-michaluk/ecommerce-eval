package shop.shopping.checkout;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;
import java.util.List;

import shop.shopping.customer.Address;
import shop.shopping.customer.Recipient;
import shop.shopping.customer.RecipientPrefill;
import shop.shopping.delivery.DeliveryMethodKind;
import shop.shopping.money.Money;
import shop.shopping.money.Totals;
import shop.shopping.order.OrderLocation;

record CheckoutView(
        String basketId,
        String checkoutId,
        CheckoutState state,
        long revision,
        String currency,
        List<RepricedLine> lines,
        Totals repricedTotals,
        Money paidTotal,
        OrderView order,
        DifferenceView difference,
        List<DeliveryOptionView> deliveryOptions,
        DeliveryView delivery,
        RecipientView recipient,
        GuardView guard) {

    record DifferenceView(MovementView productValue, MovementView delivery, MovementView totalWithDelivery) {

        static DifferenceView of(Difference difference) {
            return new DifferenceView(MovementView.of(difference.productValue()),
                    MovementView.of(difference.delivery()), MovementView.of(difference.totalWithDelivery()));
        }
    }

    record MovementView(DifferenceDirection direction, Amount amount) {

        static MovementView of(Difference.Movement movement) {
            return new MovementView(movement.direction(),
                    new Amount(movement.amount().amount(), movement.amount().currency()));
        }
    }

    record Amount(long amount, String currency) {
    }

    record OrderView(String orderHash, Instant placedAt, FulfilmentView fulfilment) {
    }

    record FulfilmentView(String processingId, String state, boolean duplicate) {
    }

    record DeliveryOptionView(String methodCode, String name, DeliveryMethodKind kind, Money price, Money listPrice,
            String promise, boolean feasible, String reason) {
    }

    record DeliveryView(String methodCode, Money price, LocationView location) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    record LocationView(OrderLocation.Kind kind, String pointId, Address address) {
    }

    record RecipientView(String name, String phone, Address address, InvoicingView invoice) {

        static RecipientView of(Recipient recipient) {
            return new RecipientView(recipient.name(), recipient.phone(), recipient.address(), invoicingOf(recipient));
        }

        static RecipientView of(RecipientPrefill prefill) {
            return new RecipientView(prefill.name(), prefill.phone(), prefill.address(), new InvoicingView(false, null, null));
        }

        private static InvoicingView invoicingOf(Recipient recipient) {
            return new InvoicingView(recipient.invoicing().needed(), recipient.invoicing().buyerName(),
                    recipient.invoicing().nip());
        }
    }

    record InvoicingView(boolean needed, String buyerName, String nip) {
    }

    record GuardView(boolean ready, List<String> reasons, List<String> missing) {
    }

    record Confirmation(String basketId, String checkoutId, CheckoutState state, OrderView order) {
    }
}
