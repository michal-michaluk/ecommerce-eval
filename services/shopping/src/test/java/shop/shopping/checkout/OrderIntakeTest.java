package shop.shopping.checkout;

import java.time.Clock;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import shop.shopping.checkout.OrderCompositionTest.OrderFixture;
import shop.shopping.error.ShoppingException;
import shop.shopping.order.Intake;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/**
 * Element 12 §Answers and D38 at the port's own boundary: every answer fulfilment gives becomes exactly one of the facts the
 * checkout holds — an {@link Intake}, or one of the port's two refusals — with a stubbed HTTP layer, so no status code is read
 * anywhere but inside the adapter.
 *
 * <p>The split the checkout's state depends on is the point of these tests: a <strong>definite</strong> answer ({@code 422},
 * {@code 409}, any other {@code 4xx}) releases the order, while an <strong>unknown</strong> one ({@code 5xx}) or a rejected
 * credential ({@code 401}, {@code 403}) keeps it frozen. A refusal that lost its code or its {@code missing[]} would still look
 * like a refusal here, which is why each one asserts the two details the error advice renders as {@code code} and
 * {@code missing[]} (element 11 §4).
 */
class OrderIntakeTest {

    static final String FULFILMENT = "http://fulfilment.test";

    private final RestClient.Builder builder = RestClient.builder();

    private final MockRestServiceServer fulfilment = MockRestServiceServer.bindTo(builder).build();

    private final OrderIntake intake = FulfilmentOrderIntakeClient.over(builder.build(), settings("2s", "10s"),
            Clock.systemUTC());

    @Test
    void startsWithTheShippedBlockAndOffersThePort() {
        new ApplicationContextRunner()
                .withUserConfiguration(FulfilmentIntakeConfiguration.class, FulfilmentOrderIntakeClient.class)
                .withBean(Clock.class, Clock::systemUTC)
                .withPropertyValues("checkout.fulfilment.base-url=" + FULFILMENT)
                .withPropertyValues("checkout.fulfilment.token-uri=" + FULFILMENT + "/token")
                .withPropertyValues("checkout.fulfilment.client-id=shopping-service-client")
                .withPropertyValues("checkout.fulfilment.client-secret=s3cr3t")
                .withPropertyValues("checkout.fulfilment.connect-timeout=2s")
                .withPropertyValues("checkout.fulfilment.read-timeout=10s")
                .run(context -> assertThat(context).hasSingleBean(OrderIntake.class));
    }

    @Test
    void acceptsTheProcessingItCreated() {
        givenAToken();
        answers(201, """
                {"processingId": "OP-2026-0002", "state": "pending"}""");

        assertThat(intake.accept(OrderFixture.anOrder()))
                .extracting(Intake::processingId, Intake::state, Intake::duplicate)
                .containsExactly("OP-2026-0002", "pending", false);
        fulfilment.verify();
    }

    @Test
    void acceptsAReplayedOrderAsADuplicate() {
        givenAToken();
        answers(200, """
                {"processingId": "OP-2026-0002", "state": "pending", "duplicate": true}""");

        assertThat(intake.accept(OrderFixture.anOrder()))
                .extracting(Intake::processingId, Intake::state, Intake::duplicate)
                .containsExactly("OP-2026-0002", "pending", true);
        fulfilment.verify();
    }

    @Test
    void refusesWhatFulfilmentCannotCompleteAndKeepsTheComponentsItNamed() {
        givenAToken();
        answers(422, """
                {"error": "ORDER_INCOMPLETE", "missing": ["lines.productNumber", "delivery.location.pointId"]}""");

        assertThatThrownBy(() -> intake.accept(OrderFixture.anOrder()))
                .isInstanceOfSatisfying(ShoppingException.class, refusal -> {
                    assertThat(refusal.error()).isEqualTo(ShoppingException.Error.FULFILMENT_REFUSED);
                    assertThat(refusal.details()).containsExactly("ORDER_INCOMPLETE",
                            List.of("lines.productNumber", "delivery.location.pointId"));
                });
        fulfilment.verify();
    }

    @Test
    void refusesAnOrderHashThatNamesAnotherContent() {
        givenAToken();
        answers(409, """
                {"error": "ORDER_HASH_CONFLICT"}""");

        assertThatThrownBy(() -> intake.accept(OrderFixture.anOrder()))
                .isInstanceOfSatisfying(ShoppingException.class, refusal -> {
                    assertThat(refusal.error()).isEqualTo(ShoppingException.Error.FULFILMENT_REFUSED);
                    assertThat(refusal.details()).containsExactly("ORDER_HASH_CONFLICT", List.of());
                });
        fulfilment.verify();
    }

    @Test
    void refusesABodyFulfilmentRejectedBeforeItLookedAtTheOrder() {
        givenAToken();
        answers(400, "");

        assertThatThrownBy(() -> intake.accept(OrderFixture.anOrder()))
                .isInstanceOfSatisfying(ShoppingException.class, refusal -> {
                    assertThat(refusal.error()).isEqualTo(ShoppingException.Error.FULFILMENT_REFUSED);
                    assertThat(refusal.details()).containsExactly("REQUEST_REJECTED", List.of());
                });
        fulfilment.verify();
    }

    @Test
    void refusesADefiniteRefusalWhoseBodyDoesNotRead() {
        givenAToken();
        answers(422, MediaType.TEXT_HTML, "<html><body>proxy</body></html>");

        assertThatThrownBy(() -> intake.accept(OrderFixture.anOrder()))
                .isInstanceOfSatisfying(ShoppingException.class, refusal -> {
                    assertThat(refusal.error()).isEqualTo(ShoppingException.Error.FULFILMENT_REFUSED);
                    assertThat(refusal.details()).containsExactly("ORDER_INCOMPLETE", List.of());
                });
        fulfilment.verify();
    }

    @Test
    void answersUnavailableWhenTheAnswerIsNeitherAnAcceptanceNorARefusal() {
        givenAToken();
        answers(202, "");

        assertThatThrownBy(() -> intake.accept(OrderFixture.anOrder()))
                .isInstanceOfSatisfying(ShoppingException.class, unexpected -> assertThat(unexpected.error())
                        .isEqualTo(ShoppingException.Error.FULFILMENT_UNAVAILABLE));
        fulfilment.verify();
    }

    @Test
    void refusesABlockThatStatesNoSecret() {
        MockEnvironment environment = new MockEnvironment()
                .withProperty("checkout.fulfilment.base-url", FULFILMENT)
                .withProperty("checkout.fulfilment.token-uri", FULFILMENT + "/token")
                .withProperty("checkout.fulfilment.client-id", "shopping-service-client")
                .withProperty("checkout.fulfilment.connect-timeout", "2s")
                .withProperty("checkout.fulfilment.read-timeout", "10s");

        assertThatThrownBy(() -> Binder.get(environment)
                .bind("checkout.fulfilment", Bindable.of(FulfilmentIntakeConfiguration.FulfilmentProperties.class))
                .orElseThrow(() -> new IllegalStateException("checkout.fulfilment does not bind")))
                .hasStackTraceContaining("checkout.fulfilment states no client-secret");
    }

    @Test
    void readsTheBaseUrlWithoutItsTrailingSlash() {
        assertThat(settings(FULFILMENT + "/", "2s", "10s").baseUrl()).isEqualTo(FULFILMENT);
    }

    @Test
    void answersUnavailableWhenItRejectsOurCredential() {
        givenAToken();
        answers(401, "");
        answers(403, "");

        assertThatThrownBy(() -> intake.accept(OrderFixture.anOrder()))
                .isInstanceOfSatisfying(ShoppingException.class, rejected -> assertThat(rejected.error())
                        .isEqualTo(ShoppingException.Error.FULFILMENT_UNAVAILABLE));
        assertThatThrownBy(() -> intake.accept(OrderFixture.anOrder()))
                .isInstanceOfSatisfying(ShoppingException.class, forbidden -> assertThat(forbidden.error())
                        .isEqualTo(ShoppingException.Error.FULFILMENT_UNAVAILABLE));
        fulfilment.verify();
    }

    @Test
    void answersUnavailableWhenItFails() {
        givenAToken();
        answers(503, """
                {"error": "Service Unavailable"}""");

        assertThatThrownBy(() -> intake.accept(OrderFixture.anOrder()))
                .isInstanceOfSatisfying(ShoppingException.class, unavailable -> assertThat(unavailable.error())
                        .isEqualTo(ShoppingException.Error.FULFILMENT_UNAVAILABLE));
        fulfilment.verify();
    }

    private void answers(int status, String body) {
        answers(status, MediaType.APPLICATION_JSON, body);
    }

    private void answers(int status, MediaType contentType, String body) {
        fulfilment.expect(requestTo(FULFILMENT + "/orders"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(HttpStatusCode.valueOf(status)).contentType(contentType).body(body));
    }

    private void givenAToken() {
        fulfilment.expect(requestTo(FULFILMENT + "/token"))
                .andRespond(withSuccess("""
                        {"access_token": "t0ken", "expires_in": 300, "token_type": "Bearer"}""",
                        MediaType.APPLICATION_JSON));
    }

    /**
     * The shipped block, with the two timeouts stated per test.
     *
     * @param connectTimeout the connect timeout, as {@code application.yml} spells it
     * @param readTimeout    the read timeout, as {@code application.yml} spells it
     * @return the block the adapter reads
     */
    static FulfilmentIntakeConfiguration.FulfilmentProperties settings(String connectTimeout, String readTimeout) {
        return settings(FULFILMENT, connectTimeout, readTimeout);
    }

    /**
     * The {@code checkout.fulfilment.*} block as the pod binds it, read through the real binder so a renamed key fails here
     * instead of on the first confirm — and with a base URL a test may point at a socket of its own.
     *
     * @param baseUrl        fulfilment's base URL, whose {@code /orders} is the one route and whose {@code /token} is the realm
     * @param connectTimeout the connect timeout, as {@code application.yml} spells it
     * @param readTimeout    the read timeout, as {@code application.yml} spells it
     * @return the block the adapter reads
     */
    static FulfilmentIntakeConfiguration.FulfilmentProperties settings(String baseUrl, String connectTimeout,
            String readTimeout) {
        MockEnvironment environment = new MockEnvironment()
                .withProperty("checkout.fulfilment.base-url", baseUrl)
                .withProperty("checkout.fulfilment.token-uri", baseUrl + "/token")
                .withProperty("checkout.fulfilment.client-id", "shopping-service-client")
                .withProperty("checkout.fulfilment.client-secret", "s3cr3t")
                .withProperty("checkout.fulfilment.connect-timeout", connectTimeout)
                .withProperty("checkout.fulfilment.read-timeout", readTimeout);
        return Binder.get(environment)
                .bind("checkout.fulfilment", Bindable.of(FulfilmentIntakeConfiguration.FulfilmentProperties.class))
                .orElseThrow(() -> new IllegalStateException("checkout.fulfilment does not bind"));
    }
}
