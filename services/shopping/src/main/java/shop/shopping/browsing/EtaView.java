package shop.shopping.browsing;

import java.time.LocalDate;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

import shop.shopping.delivery.EstimateReason;
import shop.shopping.delivery.QuotedEta;

/**
 * Element 06's sentence as the offer page carries it: the day, the cut-off that produced it, what delivery costs and the condition
 * that made it free — or no line at all beside the reason there is none.
 *
 * <p><strong>An un-arrivable date travels in this body</strong> (element 12 RULE-2, D15, D20): {@code line_shown} is {@code false},
 * {@code eta_date} is {@code null}, the cut-off and the price are absent because they belong to the day they decorate, and
 * {@code reason} names one of D20's five. The page is still a page — an out-of-stock offer is answered, never refused
 * (element 12 RULE-3).
 *
 * <p><strong>It carries what the goldens assert and nothing else.</strong> {@code relative} and {@code occasion} decorate the day in
 * element 06 and no step of element 12 states either, so the wire carries the day itself and the front end words it; {@code cost} is
 * the two facts element 06 prints — the {@code pl-PL} amount without a symbol and the currency beside it — and {@link QuotedEta.Cost}
 * supplies both, so this type computes no money.
 *
 * @param etaDate   the quoted day, {@code null} exactly when the line is not shown — the one absence the wire states as a value,
 *                  because a page reads {@code line_shown} and {@code eta_date} together (element 12 step 2)
 * @param lineShown whether the page prints the sentence — true exactly when there is a day
 * @param cutoff    the lane's cut-off as it is printed ({@code kup do 18:00}), absent when the line is not shown
 * @param cost      what delivery costs on this line, absent when the rate is unknown and whenever the line is not shown
 * @param freeWhen  the condition delivery is free under ({@code SMART}), absent unless the cost is {@code 0,00}
 * @param reason    why the sentence is not shown, absent exactly when it is shown
 */
record EtaView(
        @JsonProperty("eta_date") LocalDate etaDate,
        @JsonProperty("line_shown") boolean lineShown,
        @JsonInclude(JsonInclude.Include.NON_NULL) String cutoff,
        @JsonInclude(JsonInclude.Include.NON_NULL) CostView cost,
        @JsonProperty("free_when") @JsonInclude(JsonInclude.Include.NON_NULL) String freeWhen,
        @JsonInclude(JsonInclude.Include.NON_NULL) EstimateReason reason) {

    /** The sentence element 07 answered and element 06 rendered, as the wire carries it. */
    static EtaView of(QuotedEta eta) {
        return new EtaView(eta.etaDate(), eta.lineShown(), eta.cutoff(), CostView.ofNullable(eta.cost()),
                eta.freeWhen(), eta.reason());
    }

    /**
     * The absent line of a page that could not ask the calculation at all — no configuration to walk, or an offer stating no
     * warehouse. Element 07 RULE-6 and element 04's own field table name {@code NO_LEG_DATA} for both, and the offer is still
     * answered: an un-arrivable date is never an HTTP error (element 12 RULE-2).
     *
     * @param reason why there is no day
     * @return the absent line
     */
    static EtaView absent(EstimateReason reason) {
        return new EtaView(null, false, null, null, null, reason);
    }

    /**
     * What delivery costs on this line: the amount as {@code pl-PL} prints it and the currency it is stated in, which is element
     * 06's own pair ({@code "0,00"} beside {@code PLN}) and never the three components a basket amount carries.
     *
     * @param amount   the amount as {@link QuotedEta.Cost#amount()} prints it
     * @param currency the currency code the amount is in
     */
    record CostView(String amount, String currency) {

        static CostView ofNullable(QuotedEta.Cost cost) {
            return cost == null ? null : new CostView(cost.amount(), cost.currency());
        }
    }
}
