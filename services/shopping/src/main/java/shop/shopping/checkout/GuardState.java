package shop.shopping.checkout;

import java.util.List;
import java.util.Objects;

import shop.shopping.customer.Recipient;
import shop.shopping.delivery.DeliveryChoice;
import shop.shopping.delivery.MethodVerdicts;

record GuardState(
        List<RepricedLine> lines,
        DeliveryChoice delivery,
        MethodVerdicts feasibility,
        Recipient recipient,
        Invoicing invoicing) {

    GuardState {
        lines = List.copyOf(Objects.requireNonNull(lines, "lines"));
        Objects.requireNonNull(feasibility, "feasibility");
        Objects.requireNonNull(invoicing, "invoicing");
    }

    record Invoicing(boolean needed, String buyerName, String nip) {
    }
}
