package shop.fulfillment.processing;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import shop.fulfillment.kernel.ProcessingState;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * The readiness table of element 08, read from its specification: {@code docs/scenarios/ready-for-delivery.md}.
 *
 * <p>The table is data, not Java — every row of DT-08 is a case of that document, in the element's evaluation order, in the
 * element's own words ({@code noParcel}, {@code notPacked}, {@code onHold}, {@code positionsOpen}, {@code pastHandover}, and
 * the grant and its replay). This class only carries the cases into the decision: one {@code prove cases} spawn per test
 * class, one assertion per case, named by the case id the document authored.
 *
 * <p>Two of the rows a running order can never reach — {@code positionsOpen} and {@code pastHandover} — are cases here
 * because the decision is pure. That is the reason the specification lives in data and not in a route: what a service cannot
 * construct, a decision table can still state.
 */
class ReadyForDeliveryDecisionTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private static final String SCENARIO =
            System.getProperty("fulfillment.scenario", "docs/scenarios/ready-for-delivery.md");

    /** One case of the specification: its authored id and the two halves of its {@code data}. */
    record Case(String id, ProcessingState state, boolean positionsAllPacked, boolean parcelRegistered,
                String expectedVerdict) {
    }

    @ParameterizedTest(name = "{argumentSetName}")
    @MethodSource("cases")
    void answersTheVerdictTheTableStates(Case readiness) {
        assertThat(ReadyForDeliveryDecision.decide(readiness.state(), readiness.positionsAllPacked(),
                readiness.parcelRegistered()))
                .as("case %s: %s, allPacked=%s, parcelRegistered=%s",
                        readiness.id(), readiness.state(), readiness.positionsAllPacked(), readiness.parcelRegistered())
                .isEqualTo(verdictOf(readiness.expectedVerdict()));
    }

    /** The verdict a case expects, in the decision's own types — the one translation this runner owes the document. */
    private static ReadyForDeliveryDecision.Verdict verdictOf(String wireName) {
        return switch (wireName) {
            case "grant" -> new ReadyForDeliveryDecision.Verdict.Grant();
            case "noOp" -> new ReadyForDeliveryDecision.Verdict.NoOp();
            default -> new ReadyForDeliveryDecision.Verdict.Refuse(reasonOf(wireName));
        };
    }

    /** The document states the order's state in the wire's words, so the runner maps them back — one place, no duplication. */
    private static ProcessingState stateOf(String wireName) {
        return Arrays.stream(ProcessingState.values())
                .filter(state -> state.wireName().equals(wireName))
                .findFirst()
                .orElseThrow(() -> new AssertionError("the specification names a state the service does not have: " + wireName));
    }

    private static ReadyForDeliveryDecision.Reason reasonOf(String wireName) {
        return Arrays.stream(ReadyForDeliveryDecision.Reason.values())
                .filter(reason -> reason.wireName().equals(wireName))
                .findFirst()
                .orElseThrow(() -> new AssertionError(
                        "the specification names a verdict the decision does not have: " + wireName));
    }

    /**
     * One {@code prove cases --format json} for the whole class, one argument row per case.
     *
     * <p>A non-zero exit, an unreadable envelope or an empty {@code data} array fails the class: a table that stopped being
     * read would otherwise be a silently green suite with nothing in it.
     */
    static Stream<Arguments> cases() throws IOException, InterruptedException {
        ProveBinary.Resolved proveBinary = ProveBinary.resolve();
        Process prove = new ProcessBuilder(proveBinary.command(), "cases", SCENARIO, "--format", "json")
                .redirectErrorStream(true)
                .start();
        JsonNode envelope = MAPPER.readTree(prove.getInputStream());
        assertEquals(0, prove.waitFor(), "prove cases " + Path.of(SCENARIO) + " with " + proveBinary.command()
                + " (" + proveBinary.origin() + "): " + envelope);

        JsonNode printed = envelope.path("data");
        assertFalse(printed.isEmpty(), "the specification printed no case: " + envelope);

        List<Arguments> rows = new ArrayList<>();
        for (JsonNode printedCase : printed) {
            JsonNode readiness = printedCase.path("data").path("readiness");
            rows.add(Arguments.argumentSet(printedCase.path("id").asText(), new Case(
                    printedCase.path("id").asText(),
                    stateOf(readiness.path("state").asText()),
                    readiness.path("positionsAllPacked").asBoolean(),
                    readiness.path("parcelRegistered").asBoolean(),
                    printedCase.path("data").path("expected").path("verdict").asText())));
        }
        return rows.stream();
    }
}
