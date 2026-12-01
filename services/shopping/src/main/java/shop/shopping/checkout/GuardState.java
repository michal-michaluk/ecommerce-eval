package shop.shopping.checkout;

import java.util.List;
import java.util.Objects;

import shop.shopping.customer.Recipient;
import shop.shopping.delivery.DeliveryChoice;
import shop.shopping.delivery.MethodVerdicts;

/**
 * Everything element 10 C1–C5 read, and nothing else: the re-priced lines, the one delivery choice, element 09's verdicts for this
 * very content, the recipient and its invoicing half (element 10 §Interface, D27).
 *
 * <p><strong>No payment field and no total.</strong> The confirmation is obtained after this decision, as step 5 of one transaction,
 * so a state the guard is asked about always has none; a condition on it could never be satisfied on the read path that computes the
 * verdict on every {@code GET}, which would make {@code ready: true} unreachable (element 11 §1/§4, D22, G16). Nothing here is
 * derived either: the lines are element 08's output, the verdicts are element 09's, and {@code delivery}/{@code recipient} are the
 * aggregate's stored values (D14, D21).
 *
 * <p>{@code delivery} and {@code recipient} are nullable and mean "not chosen" and "never saved" — the two absences C1 and C3
 * refuse, never an absent JSON key (element 11 §1's null policy). {@code feasibility} is never null: element 09 answers a row for
 * every offered entry and for the requested code, so "nothing chosen" is stated by {@code delivery} alone and never by an empty
 * list. {@code invoicing} is the recipient's invoice block carried <em>separately</em> from it, because it is a sibling block of the
 * payload whose paths are {@code invoice.*} and not {@code recipient.*} (element 11 §3, D50) — so a checkout whose recipient was
 * never saved still names the invoice it lacked (G12).
 *
 * @param lines       element 08's per-line answer, one row per handover row — C5's only input (element 14 §Port)
 * @param delivery    the one method the customer chose, absent while none is (D21)
 * @param feasibility element 09's verdicts for this content, in the catalogue's configured order
 * @param recipient   the saved recipient with its address, absent when none was ever saved (D14)
 * @param invoicing   the invoice block as captured, {@code needed: false} making C4 vacuous (D12)
 */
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

    /**
     * The invoice block of element 11 §3 as the customer stated it, not as {@link Recipient.Invoicing} stores it: a flag on with a
     * blank component is exactly the state C4 refuses, so this record accepts the incompleteness the write route would already have
     * answered {@code 422} for (element 10 C4, element 05 RULE-4/RULE-5, D12).
     *
     * <p>With the flag off the company fields are ignored rather than required — a payload that carried them asked for no document,
     * so nothing about the data can be incomplete (element 05 RULE-4).
     *
     * @param needed    the page's checkbox
     * @param buyerName the company the invoice is issued to, blank when the customer stated none
     * @param nip       the tax id, blank when the customer stated none — no checksum, no VAT (D12)
     */
    record Invoicing(boolean needed, String buyerName, String nip) {
    }
}
