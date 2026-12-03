package shop.shopping.checkout;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;

import shop.shopping.delivery.DeliveryMethod;
import shop.shopping.delivery.DeliveryMethodKind;
import shop.shopping.delivery.MethodRequest;
import shop.shopping.delivery.MethodVerdict;
import shop.shopping.delivery.MethodVerdicts;
import shop.shopping.offer.Availability;
import shop.shopping.money.Money;
import shop.shopping.money.MoneyFixture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Element 09 as a table (I1–I13): every row states the configured catalogue, the content and the choice, and asserts the ordered
 * {@code (methodCode, feasible, reason)} rows the decision answers — catalogue order preserved, a requested-but-unoffered code
 * appended last (I7, I8, I11), an empty content excluding nothing (I10), and the reserved {@code CONTENT_NOT_ELIGIBLE} reached
 * from configuration (I9) and from a content fact a line states as unmet (I12) — never from a declared fact the content says
 * nothing about (I13).
 *
 * <p>The rows outside the table pin what a row cannot: determinism (same request, same verdicts), the three reason codes' wire
 * spelling, precedence where two rules would both refuse (M2 and M3 answer before M4), the one admitted configuration value, and
 * the shipped configuration — which the fixture reads as "excludes nothing", so every offered method is feasible for every
 * content (Q10).
 */
class DeliveryMethodsPolicyTest {

    /** The shipped block itself, read from the module's main resources — never a test-resource file of the same name. */
    private static final Resource SHIPPED = new FileSystemResource("src/main/resources/application.yml");

    @ParameterizedTest(name = "{0}")
    @MethodSource("theRows")
    void answersTheOrderedRowsTheScenarioStates(DeliveryMethodsPolicyFixture.Row table) {
        assertThat(table.answer().rows()).containsExactlyElementsOf(table.expected());
    }

    @Test
    void answersTheSameVerdictsForTheSameRequest() {
        DeliveryMethodsPolicy policy = DeliveryMethodsPolicyFixture.policyExcludingNothing();
        MethodRequest request = DeliveryMethodsPolicyFixture.aPointChoiceOnTheSample();

        assertThat(policy.decide(request)).isEqualTo(policy.decide(request));
    }

    @Test
    void spellsTheReasonCodesTheWireCarries() {
        assertThat(List.of(MethodVerdict.METHOD_UNKNOWN, MethodVerdict.CONTENT_NOT_ELIGIBLE, MethodVerdict.LOCATION_REQUIRED))
                .containsExactly("METHOD_UNKNOWN", "CONTENT_NOT_ELIGIBLE", "LOCATION_REQUIRED");
    }

    @Test
    void answersConfigurationAndADeclaredFactBeforeADestination() {
        MethodVerdicts configured = DeliveryMethodsPolicyFixture.aLockerExclusion()
                .decide(DeliveryMethodsPolicyFixture.aLockerChosenWithoutADestination());
        MethodVerdicts declared = DeliveryMethodsPolicyFixture.policyExcludingNothing()
                .decide(DeliveryMethodsPolicyFixture.aOneBoxDeclaringAPointFactChosenWithoutADestination());

        assertThat(reasonOf(configured, DeliveryMethodsPolicyFixture.LOCKER))
                .isEqualTo(MethodVerdict.CONTENT_NOT_ELIGIBLE);
        assertThat(reasonOf(declared, DeliveryMethodsPolicyFixture.ONE_BOX))
                .isEqualTo(MethodVerdict.CONTENT_NOT_ELIGIBLE);
    }

    @Test
    void refusesAVerdictTheFixtureDoesNotAdmit() {
        assertThatThrownBy(() -> new FixtureDeliveryMethodsPolicy(Map.of("AUTOMAT_PACZKOWY", "excluded:LOCATION_REQUIRED")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("excluded:CONTENT_NOT_ELIGIBLE");
        assertThatThrownBy(() -> new FixtureDeliveryMethodsPolicy(Map.of("COURIER", "feasible")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("COURIER");
    }

    @Test
    void readsTheSwitchSoASwitchedOffEntrySuppliesNoRow() {
        MethodRequest configured = DeliveryMethodsPolicyFixture.request(DeliveryMethodsPolicyFixture.configured(false, List.of()),
                DeliveryMethodsPolicyFixture.contentOfTwoLines(),
                DeliveryMethodsPolicyFixture.chosen(DeliveryMethodsPolicyFixture.COURIER, null));

        MethodVerdicts verdicts = DeliveryMethodsPolicyFixture.policyExcludingNothing().decide(configured);

        assertThat(verdicts.rows()).extracting(MethodVerdict::methodCode)
                .containsExactly(DeliveryMethodsPolicyFixture.ONE_BOX, DeliveryMethodsPolicyFixture.PICKUP_POINT,
                        DeliveryMethodsPolicyFixture.LOCKER, DeliveryMethodsPolicyFixture.COURIER);
        assertThat(reasonOf(verdicts, DeliveryMethodsPolicyFixture.COURIER)).isEqualTo(MethodVerdict.METHOD_UNKNOWN);
    }

    @Test
    void ignoresAConfiguredEntryTheCatalogueDoesNotOffer() {
        DeliveryMethodsPolicy policy = new FixtureDeliveryMethodsPolicy(
                Map.of(DeliveryMethodsPolicyFixture.UNOFFERED, DeliveryMethodsPolicyFixture.EXCLUDED));

        assertThat(policy.decide(DeliveryMethodsPolicyFixture.aPointChoiceOnTheSample()).rows())
                .allMatch(MethodVerdict::feasible);
    }

    @Test
    void answersMethodUnknownBeforeAConfiguredExclusion() {
        DeliveryMethodsPolicy policy = new FixtureDeliveryMethodsPolicy(
                Map.of(DeliveryMethodsPolicyFixture.UNOFFERED, DeliveryMethodsPolicyFixture.EXCLUDED));

        assertThat(reasonOf(policy.decide(DeliveryMethodsPolicyFixture.aUnofferedChoiceOnTheSample()),
                DeliveryMethodsPolicyFixture.UNOFFERED)).isEqualTo(MethodVerdict.METHOD_UNKNOWN);
    }

    @Test
    void excludesAMethodAStatedFactRulesOut() {
        MethodVerdicts verdicts = DeliveryMethodsPolicyFixture.policyExcludingNothing()
                .decide(DeliveryMethodsPolicyFixture.aDeclaredPointFactStatedUnmet());

        assertThat(reasonOf(verdicts, DeliveryMethodsPolicyFixture.ONE_BOX)).isEqualTo(MethodVerdict.CONTENT_NOT_ELIGIBLE);
        assertThat(reasonOf(verdicts, DeliveryMethodsPolicyFixture.COURIER)).isNull();
    }

    @Test
    void excludesNothingForADeclaredFactNoLineStates() {
        MethodVerdicts verdicts = DeliveryMethodsPolicyFixture.policyExcludingNothing()
                .decide(DeliveryMethodsPolicyFixture.aDeclaredPointFactTheContentSaysNothingAbout());

        assertThat(verdicts.rows()).allMatch(MethodVerdict::feasible);
    }

    @Test
    void refusesAVerdictWithAReasonNoRuleProduces() {
        assertThatThrownBy(() -> MethodVerdict.excluded(DeliveryMethodsPolicyFixture.ONE_BOX, "SOMETHING"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("SOMETHING");
        assertThatThrownBy(() -> MethodVerdict.excluded(DeliveryMethodsPolicyFixture.ONE_BOX, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("feasible false");
    }

    @Test
    void refusesAChoiceThatNamesNoMethod() {
        assertThatThrownBy(() -> DeliveryMethodsPolicyFixture.chosen(" ", null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("methodCode");
    }

    @Test
    void excludesNothingWithTheShippedConfiguration() {
        new ApplicationContextRunner()
                .withUserConfiguration(DeliveryMethodsPolicyConfiguration.class)
                .withInitializer(context -> sourcesOf(SHIPPED)
                        .forEach(source -> context.getEnvironment().getPropertySources().addFirst(source)))
                .run(context -> assertThat(context.getBean(DeliveryMethodsPolicy.class)
                        .decide(DeliveryMethodsPolicyFixture.aPointChoiceOnTheSample()).rows())
                        .allMatch(MethodVerdict::feasible));
    }

    @Test
    void handsTheReservedKeyToThePolicy() {
        new ApplicationContextRunner()
                .withUserConfiguration(DeliveryMethodsPolicyConfiguration.class)
                .withPropertyValues("checkout.delivery.policy.fixture.AUTOMAT_PACZKOWY=excluded:CONTENT_NOT_ELIGIBLE")
                .run(context -> assertThat(reasonOf(context.getBean(DeliveryMethodsPolicy.class)
                        .decide(DeliveryMethodsPolicyFixture.aPointChoiceOnTheSample()), DeliveryMethodsPolicyFixture.LOCKER))
                        .isEqualTo(MethodVerdict.CONTENT_NOT_ELIGIBLE));
    }

    static Stream<DeliveryMethodsPolicyFixture.Row> theRows() {
        return DeliveryMethodsPolicyFixture.rows();
    }

    private static String reasonOf(MethodVerdicts verdicts, String methodCode) {
        return verdicts.rows().stream()
                .filter(row -> row.methodCode().equals(methodCode))
                .findFirst()
                .orElseThrow()
                .reason();
    }

    private static List<PropertySource<?>> sourcesOf(Resource resource) {
        try {
            return new YamlPropertySourceLoader().load("configured", resource);
        } catch (IOException unreadable) {
            throw new UncheckedIOException(unreadable);
        }
    }

    /**
     * The catalogue, the content, the choice and the expected verdicts of every row, all built here because a payload is wider
     * than two parameters ({@code test.new-needs-factory}).
     */
    public static final class DeliveryMethodsPolicyFixture {

        static final String ONE_BOX = "ALLEGRO_ONE_BOX";
        static final String COURIER = "COURIER";
        static final String PICKUP_POINT = "PUNKT_ODBIORU";
        static final String LOCKER = "AUTOMAT_PACZKOWY";
        static final String UNOFFERED = "INPOST_LOCKER";
        static final String POINT_ID = "POINT-WRO-001";
        static final String SELLER = "UGREEN_POLSKA";
        static final String EXCLUDED = "excluded:CONTENT_NOT_ELIGIBLE";

        private static final String X_WING = "OF-1001";
        private static final String FALCON = "OF-1002";
        private static final String PROMISE = "dostawa jutro – kup do 17:50";
        private static final String FITS_A_POINT = "fitsPoint";

        private DeliveryMethodsPolicyFixture() {
        }

        static Stream<Row> rows() {
            List<DeliveryMethod> sample = offered(true, List.of());
            List<MethodRequest.ContentLine> content = contentOfTwoLines();

            return Stream.of(
                    new Row("I1 ALLEGRO_ONE_BOX chosen with its point", policyExcludingNothing(),
                            request(sample, content, chosen(ONE_BOX, aPoint())),
                            allFeasible(ONE_BOX, COURIER, PICKUP_POINT, LOCKER)),
                    new Row("I2 ALLEGRO_ONE_BOX chosen without a destination", policyExcludingNothing(),
                            request(sample, content, chosen(ONE_BOX, null)),
                            verdicts(excluded(ONE_BOX, MethodVerdict.LOCATION_REQUIRED), feasible(COURIER),
                                    feasible(PICKUP_POINT), feasible(LOCKER))),
                    new Row("I3 ALLEGRO_ONE_BOX chosen with an address", policyExcludingNothing(),
                            request(sample, content, chosen(ONE_BOX, anAddress())),
                            verdicts(excluded(ONE_BOX, MethodVerdict.LOCATION_REQUIRED), feasible(COURIER),
                                    feasible(PICKUP_POINT), feasible(LOCKER))),
                    new Row("I4 ALLEGRO_ONE_BOX chosen with a point that carries no id", policyExcludingNothing(),
                            request(sample, content, chosen(ONE_BOX, aPointWithoutItsId())),
                            verdicts(excluded(ONE_BOX, MethodVerdict.LOCATION_REQUIRED), feasible(COURIER),
                                    feasible(PICKUP_POINT), feasible(LOCKER))),
                    new Row("I5 COURIER chosen with an address", policyExcludingNothing(),
                            request(sample, content, chosen(COURIER, anAddress())),
                            allFeasible(ONE_BOX, COURIER, PICKUP_POINT, LOCKER)),
                    new Row("I6 COURIER chosen with a point", policyExcludingNothing(),
                            request(sample, content, chosen(COURIER, aPoint())),
                            verdicts(feasible(ONE_BOX), excluded(COURIER, MethodVerdict.LOCATION_REQUIRED),
                                    feasible(PICKUP_POINT), feasible(LOCKER))),
                    new Row("I7 COURIER switched off and chosen anyway", policyExcludingNothing(),
                            request(offered(false, List.of()), content, chosen(COURIER, anAddress())),
                            verdicts(feasible(ONE_BOX), feasible(PICKUP_POINT), feasible(LOCKER),
                                    excluded(COURIER, MethodVerdict.METHOD_UNKNOWN))),
                    new Row("I8 INPOST_LOCKER requested and not offered", policyExcludingNothing(),
                            request(sample, content, chosen(UNOFFERED, aPoint())),
                            verdicts(feasible(ONE_BOX), feasible(COURIER), feasible(PICKUP_POINT), feasible(LOCKER),
                                    excluded(UNOFFERED, MethodVerdict.METHOD_UNKNOWN))),
                    new Row("I9 AUTOMAT_PACZKOWY excluded by configuration", aLockerExclusion(),
                            request(sample, content, chosen(LOCKER, aPoint())),
                            verdicts(feasible(ONE_BOX), feasible(COURIER), feasible(PICKUP_POINT),
                                    excluded(LOCKER, MethodVerdict.CONTENT_NOT_ELIGIBLE))),
                    new Row("I10 no content at all", policyExcludingNothing(),
                            request(sample, List.of(), Optional.empty()),
                            allFeasible(ONE_BOX, COURIER, PICKUP_POINT, LOCKER)),
                    new Row("I11 nothing offered and ALLEGRO_ONE_BOX requested", policyExcludingNothing(),
                            request(List.of(), content, chosen(ONE_BOX, aPoint())),
                            verdicts(excluded(ONE_BOX, MethodVerdict.METHOD_UNKNOWN))),
                    new Row("I12 ALLEGRO_ONE_BOX declaring itself a point method for this content", policyExcludingNothing(),
                            request(offered(true, List.of(FITS_A_POINT)), aContentStatingAPointFact(), chosen(ONE_BOX, aPoint())),
                            verdicts(excluded(ONE_BOX, MethodVerdict.CONTENT_NOT_ELIGIBLE), feasible(COURIER),
                                    feasible(PICKUP_POINT), feasible(LOCKER))),
                    new Row("I13 the same entry declared for a content stating no fact", policyExcludingNothing(),
                            request(offered(true, List.of(FITS_A_POINT)), content, chosen(ONE_BOX, aPoint())),
                            allFeasible(ONE_BOX, COURIER, PICKUP_POINT, LOCKER)));
        }

        static MethodRequest aPointChoiceOnTheSample() {
            return request(offered(true, List.of()), contentOfTwoLines(), chosen(ONE_BOX, aPoint()));
        }

        static MethodRequest aOneBoxDeclaringAPointFactChosenWithoutADestination() {
            return request(offered(true, List.of(FITS_A_POINT)), aContentStatingAPointFact(), chosen(ONE_BOX, null));
        }

        static MethodRequest aDeclaredPointFactStatedUnmet() {
            return request(offered(true, List.of(FITS_A_POINT)), aContentStatingAPointFact(), chosen(ONE_BOX, aPoint()));
        }

        static MethodRequest aDeclaredPointFactTheContentSaysNothingAbout() {
            return request(offered(true, List.of(FITS_A_POINT)), contentOfTwoLines(), chosen(ONE_BOX, aPoint()));
        }

        static MethodRequest aUnofferedChoiceOnTheSample() {
            return request(offered(true, List.of()), contentOfTwoLines(), chosen(UNOFFERED, aPoint()));
        }

        static MethodRequest aLockerChosenWithoutADestination() {
            return request(offered(true, List.of()), contentOfTwoLines(), chosen(LOCKER, null));
        }

        static DeliveryMethodsPolicy policyExcludingNothing() {
            return new FixtureDeliveryMethodsPolicy(Map.of());
        }

        static DeliveryMethodsPolicy aLockerExclusion() {
            return new FixtureDeliveryMethodsPolicy(Map.of(LOCKER, EXCLUDED));
        }

        /**
         * Element 04's catalogue as a deployment configures it: the four codes of element 09's sample configuration, with the
         * courier switchable and one box's declared content facts the only thing I12 varies.
         */
        static List<DeliveryMethod> configured(boolean courierEnabled, List<String> oneBoxContentFacts) {
            return List.of(
                    method(ONE_BOX, DeliveryMethodKind.point, true, oneBoxContentFacts),
                    method(COURIER, DeliveryMethodKind.address, courierEnabled, List.of()),
                    method(PICKUP_POINT, DeliveryMethodKind.point, true, List.of()),
                    method(LOCKER, DeliveryMethodKind.point, true, List.of()));
        }

        /** The same catalogue as the port offers it — what a caller reads from {@link DeliveryMethods#methods()} (RULE-7). */
        static List<DeliveryMethod> offered(boolean courierEnabled, List<String> oneBoxContentFacts) {
            return new ConfiguredDeliveryMethods(configured(courierEnabled, oneBoxContentFacts)).methods();
        }

        static List<MethodRequest.ContentLine> contentOfTwoLines() {
            return List.of(aLine(X_WING), aLine(FALCON));
        }

        /**
         * I12's content: the second line is the washing machine — it states the one fact the entry declares, as unmet, which is
         * the per-line selection element 09 §Variants describes and no handover can carry today (Q10).
         */
        static List<MethodRequest.ContentLine> aContentStatingAPointFact() {
            return List.of(aLine(X_WING), aLineStatingThatItDoesNotFitAPoint(FALCON));
        }

        static MethodRequest request(List<DeliveryMethod> catalogue, List<MethodRequest.ContentLine> content,
                Optional<MethodRequest.Requested> requested) {
            return new MethodRequest(catalogue, content, requested);
        }

        static Optional<MethodRequest.Requested> chosen(String methodCode, MethodRequest.Location location) {
            return Optional.of(new MethodRequest.Requested(methodCode, location));
        }

        static List<MethodVerdict> allFeasible(String... methodCodes) {
            return Arrays.stream(methodCodes).map(MethodVerdict::feasible).toList();
        }

        static List<MethodVerdict> verdicts(MethodVerdict... rows) {
            return List.of(rows);
        }

        private static MethodVerdict feasible(String methodCode) {
            return MethodVerdict.feasible(methodCode);
        }

        private static MethodVerdict excluded(String methodCode, String reason) {
            return MethodVerdict.excluded(methodCode, reason);
        }

        private static MethodRequest.Location aPoint() {
            return new MethodRequest.Location(DeliveryMethodKind.point, POINT_ID);
        }

        private static MethodRequest.Location aPointWithoutItsId() {
            return new MethodRequest.Location(DeliveryMethodKind.point, null);
        }

        private static MethodRequest.Location anAddress() {
            return new MethodRequest.Location(DeliveryMethodKind.address, null);
        }

        private static MethodRequest.ContentLine aLine(String offerId) {
            return new MethodRequest.ContentLine(offerId, SELLER, 1, Availability.available());
        }

        /** A line that states the declared fact as unmet — the only shape M3 excludes a method on (I12). */
        private static MethodRequest.ContentLine aLineStatingThatItDoesNotFitAPoint(String offerId) {
            return new MethodRequest.ContentLine(offerId, SELLER, 1, Availability.available(),
                    Map.of(FITS_A_POINT, false));
        }

        private static DeliveryMethod method(String code, DeliveryMethodKind kind, boolean enabled, List<String> contentFacts) {
            return new DeliveryMethod(code, nameOf(code), kind, Money.zero(MoneyFixture.PLN), null, enabled, PROMISE,
                    contentFacts);
        }

        private static String nameOf(String code) {
            return switch (code) {
                case ONE_BOX -> "Allegro Delivery";
                case COURIER -> "Kurier";
                case PICKUP_POINT -> "Punkt odbioru";
                default -> "Automat paczkowy";
            };
        }

        /**
         * One row of the table: the policy a deployment would wire, the request it decides and the verdicts element 09 expects,
         * in the order element 11 §1 renders them.
         *
         * @param row      the row's identity, so a failed assertion names I1 rather than a payload
         * @param policy   the decision under test, configured as the row's configuration states
         * @param request  the catalogue, the content and the choice the row feeds it
         * @param expected the ordered {@code (methodCode, feasible, reason)} rows
         */
        record Row(String row, DeliveryMethodsPolicy policy, MethodRequest request, List<MethodVerdict> expected) {

            MethodVerdicts answer() {
                return policy.decide(request);
            }

            @Override
            public String toString() {
                return row;
            }
        }
    }
}
