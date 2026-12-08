package shop.shopping.browsing;

import java.time.LocalDate;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

import shop.shopping.delivery.EstimateReason;
import shop.shopping.delivery.QuotedEta;

record EtaView(
        @JsonProperty("eta_date") LocalDate etaDate,
        @JsonProperty("line_shown") boolean lineShown,
        @JsonInclude(JsonInclude.Include.NON_NULL) String cutoff,
        @JsonInclude(JsonInclude.Include.NON_NULL) CostView cost,
        @JsonProperty("free_when") @JsonInclude(JsonInclude.Include.NON_NULL) String freeWhen,
        @JsonInclude(JsonInclude.Include.NON_NULL) EstimateReason reason) {

    static EtaView of(QuotedEta eta) {
        return new EtaView(eta.etaDate(), eta.lineShown(), eta.cutoff(), CostView.ofNullable(eta.cost()),
                eta.freeWhen(), eta.reason());
    }

    static EtaView absent(EstimateReason reason) {
        return new EtaView(null, false, null, null, null, reason);
    }

    record CostView(String amount, String currency) {

        static CostView ofNullable(QuotedEta.Cost cost) {
            return cost == null ? null : new CostView(cost.amount(), cost.currency());
        }
    }
}
