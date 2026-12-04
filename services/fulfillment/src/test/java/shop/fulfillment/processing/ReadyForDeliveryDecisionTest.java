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

class ReadyForDeliveryDecisionTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private static final String SCENARIO =
            System.getProperty("fulfillment.scenario", "docs/scenarios/ready-for-delivery.md");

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

    private static ReadyForDeliveryDecision.Verdict verdictOf(String wireName) {
        return switch (wireName) {
            case "grant" -> new ReadyForDeliveryDecision.Verdict.Grant();
            case "noOp" -> new ReadyForDeliveryDecision.Verdict.NoOp();
            default -> new ReadyForDeliveryDecision.Verdict.Refuse(reasonOf(wireName));
        };
    }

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

    private static Process proveCasesOf(ProveBinary.Resolved proveBinary) throws IOException {
        List<String> command = new ArrayList<>(List.of(proveBinary.command()));
        command.addAll(List.of("cases", SCENARIO, "--format", "json"));
        return new ProcessBuilder(command).redirectErrorStream(true).start();
    }

    public static final class CaseFixture {

        static Case of(JsonNode printedCase) {
            JsonNode readiness = printedCase.path("data").path("readiness");
            return new Case(printedCase.path("id").asText(), stateOf(readiness.path("state").asText()),
                    readiness.path("positionsAllPacked").asBoolean(), readiness.path("parcelRegistered").asBoolean(),
                    printedCase.path("data").path("expected").path("verdict").asText());
        }
    }

    static Stream<Arguments> cases() throws IOException, InterruptedException {
        ProveBinary.Resolved proveBinary = ProveBinary.resolve();
        Process prove = proveCasesOf(proveBinary);
        JsonNode envelope = MAPPER.readTree(prove.getInputStream());
        assertEquals(0, prove.waitFor(), "prove cases " + Path.of(SCENARIO) + " with " + proveBinary.command()
                + " (" + proveBinary.origin() + "): " + envelope);

        JsonNode printed = envelope.path("data");
        assertFalse(printed.isEmpty(), "the specification printed no case: " + envelope);

        List<Arguments> rows = new ArrayList<>();
        for (JsonNode printedCase : printed) {
            rows.add(Arguments.argumentSet(printedCase.path("id").asText(), CaseFixture.of(printedCase)));
        }
        return rows.stream();
    }
}
