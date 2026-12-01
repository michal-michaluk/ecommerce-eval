package shop.shopping.checkout;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.mock.http.client.MockClientHttpRequest;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.RequestMatcher;
import org.springframework.test.web.client.response.DefaultResponseCreator;
import org.springframework.web.client.RestClient;

import shop.shopping.checkout.OrderCompositionTest.OrderFixture;
import shop.shopping.error.ShoppingException;
import shop.shopping.order.Order;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/**
 * Element 12 §What we send: the body fulfilment's contract of record accepts, the one credential both hops present, and the two
 * configured timeouts that bound the one blocking call.
 *
 * <p>Two bodies are asserted whole and strictly — the pick-up point and the address — because that is where our model and
 * fulfilment's wire differ: a destination carries its kind and <strong>exactly one</strong> payload, and {@code placedAt} crosses
 * as an ISO-8601 instant. Everything else the order carries is already spelled as fulfilment spells it (element 06 §Field
 * mapping, fulfilment element 12 §Contract).
 *
 * <p>The token is proven twice: it is minted by a {@code grant_type=client_credentials} request carrying the configured client
 * and secret, and it is reused, because a second order makes no second token request (element 12 §Obtaining the scope, D45).
 */
class FulfilmentOrderIntakeTest {

    private static final String ORDERS = OrderIntakeTest.FULFILMENT + "/orders";

    private static final String TOKEN = "t0ken";

    private final RestClient.Builder builder = RestClient.builder();

    private final MockRestServiceServer fulfilment = MockRestServiceServer.bindTo(builder).build();

    private final List<byte[]> sent = new ArrayList<>();

    private final OrderIntake intake = FulfilmentOrderIntakeClient.over(builder.build(),
            OrderIntakeTest.settings("2s", "10s"), Clock.systemUTC());

    @Test
    void sendsTheOrderInTheShapeFulfilmentAccepts() {
        givenAToken();
        fulfilment.expect(requestTo(ORDERS))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN))
                .andExpect(header(HttpHeaders.CONTENT_TYPE, matchesPattern("application/json.*")))
                .andExpect(header(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE))
                .andExpect(content().json(pointOrderBody(), JsonCompareMode.STRICT))
                .andRespond(answered(201, """
                        {"processingId": "OP-2026-0002", "state": "pending"}"""));

        assertThat(intake.accept(OrderFixture.storedWith("sha256:4d0a7e19")).processingId())
                .isEqualTo("OP-2026-0002");
        fulfilment.verify();
    }

    @Test
    void sendsAnAddressDestinationWithoutAPointWhenTheMethodGoesToAnAddress() {
        givenAToken();
        fulfilment.expect(requestTo(ORDERS))
                .andExpect(content().json(addressOrderBody(), JsonCompareMode.STRICT))
                .andRespond(answered(201, """
                        {"processingId": "OP-2026-0002", "state": "pending"}"""));

        assertThat(intake.accept(anAddressOrder()).state()).isEqualTo("pending");
        fulfilment.verify();
    }

    @Test
    void mintsTheServiceTokenByClientCredentialsAndReusesItForTheNextOrder() {
        fulfilment.expect(requestTo(OrderIntakeTest.FULFILMENT + "/token"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header(HttpHeaders.CONTENT_TYPE, matchesPattern("application/x-www-form-urlencoded.*")))
                .andExpect(content().string("grant_type=client_credentials&client_id=shopping-service-client"
                        + "&client_secret=s3cr3t&scope=shopping-service"))
                .andRespond(withSuccess("""
                        {"access_token": "t0ken", "expires_in": 300, "token_type": "Bearer"}""",
                        MediaType.APPLICATION_JSON));
        fulfilment.expect(requestTo(ORDERS))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN))
                .andRespond(answered(201, """
                        {"processingId": "OP-2026-0002", "state": "pending"}"""));
        fulfilment.expect(requestTo(ORDERS))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN))
                .andRespond(answered(200, """
                        {"processingId": "OP-2026-0002", "state": "pending", "duplicate": true}"""));

        assertThat(intake.accept(OrderFixture.anOrder()).duplicate()).isFalse();
        assertThat(intake.accept(OrderFixture.anOrder()).duplicate()).isTrue();
        fulfilment.verify();
    }

    @Test
    void resendsTheStoredOrderByteForByte() {
        givenAToken();
        Order once = OrderFixture.storedWith("sha256:4d0a7e19");
        Order again = OrderFixture.storedWith("sha256:4d0a7e19");
        fulfilment.expect(requestTo(ORDERS))
                .andExpect(content().json(pointOrderBody(), JsonCompareMode.STRICT))
                .andExpect(captured())
                .andRespond(answered(201, """
                        {"processingId": "OP-2026-0002", "state": "pending"}"""));
        fulfilment.expect(requestTo(ORDERS))
                .andExpect(content().json(pointOrderBody(), JsonCompareMode.STRICT))
                .andExpect(captured())
                .andRespond(answered(200, """
                        {"processingId": "OP-2026-0002", "state": "pending", "duplicate": true}"""));

        assertThat(intake.accept(once).processingId()).isEqualTo("OP-2026-0002");
        assertThat(intake.accept(again).duplicate()).isTrue();
        assertThat(sent).hasSize(2);
        assertThat(sent.get(0)).isNotEmpty();
        assertThat(sent.get(1)).isEqualTo(sent.get(0));
        fulfilment.verify();
    }

    @Test
    void answersUnavailableWhenTheTokenEndpointRejectsTheClient() {
        fulfilment.expect(requestTo(OrderIntakeTest.FULFILMENT + "/token"))
                .andRespond(answered(401, """
                        {"error": "invalid_client"}"""));

        assertThatThrownBy(() -> intake.accept(OrderFixture.anOrder()))
                .isInstanceOfSatisfying(ShoppingException.class, refused -> {
                    assertThat(refused.error()).isEqualTo(ShoppingException.Error.FULFILMENT_UNAVAILABLE);
                    assertThat(refused).hasMessageContaining("the token endpoint issued no token");
                });
        fulfilment.verify();
    }

    @Test
    void mintsAnotherTokenOnceTheCachedOneIsInsideItsSafetyMargin() {
        SteppingClock clock = new SteppingClock();
        OrderIntake cached = FulfilmentOrderIntakeClient.over(builder.build(), OrderIntakeTest.settings("2s", "10s"),
                clock);
        givenAToken();
        answers(201);
        answers(201);
        givenAToken();
        answers(201);

        assertThat(cached.accept(OrderFixture.anOrder()).state()).isEqualTo("pending");
        clock.advance(Duration.ofSeconds(269));
        assertThat(cached.accept(OrderFixture.anOrder()).state()).isEqualTo("pending");
        clock.advance(Duration.ofSeconds(2));
        assertThat(cached.accept(OrderFixture.anOrder()).state()).isEqualTo("pending");
        fulfilment.verify();
    }

    @Test
    void answersUnavailableWhenTheTokenEndpointStatesNoToken() {
        fulfilment.expect(requestTo(OrderIntakeTest.FULFILMENT + "/token"))
                .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> intake.accept(OrderFixture.anOrder()))
                .isInstanceOfSatisfying(ShoppingException.class, unavailable -> assertThat(unavailable.error())
                        .isEqualTo(ShoppingException.Error.FULFILMENT_UNAVAILABLE));
        fulfilment.verify();
    }

    @Test
    void answersUnavailableWhenFulfilmentDoesNotAnswerWithinTheReadTimeout() throws IOException {
        CountDownLatch held = new CountDownLatch(1);
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.setExecutor(Executors.newCachedThreadPool());
        server.createContext("/token", exchange -> responded(exchange, """
                {"access_token": "t0ken", "expires_in": 300}"""));
        server.createContext("/orders", exchange -> heldOpen(held, exchange));
        server.start();
        try {
            FulfilmentIntakeConfiguration.FulfilmentProperties quick =
                    OrderIntakeTest.settings("http://127.0.0.1:" + server.getAddress().getPort(), "2s", "300ms");
            OrderIntake stalled = FulfilmentOrderIntakeClient.over(FulfilmentOrderIntakeClient.httpClient(quick), quick,
                    Clock.systemUTC());

            assertThatThrownBy(() -> stalled.accept(OrderFixture.anOrder()))
                    .isInstanceOfSatisfying(ShoppingException.class, unavailable -> assertThat(unavailable.error())
                            .isEqualTo(ShoppingException.Error.FULFILMENT_UNAVAILABLE));
        } finally {
            held.countDown();
            server.stop(0);
        }
    }

    private static Order anAddressOrder() {
        return OrderFixture.anOrderOf(
                OrderFixture.aFrozenCheckout(OrderFixture.aCourierAt(OrderFixture.OTHER_ADDRESS),
                        OrderFixture.aConsumerAt(OrderFixture.OTHER_ADDRESS)),
                OrderFixture.aRepricing(OrderFixture.aLine()), OrderFixture.PAY_DEFERRED, OrderFixture.PLACED_AT);
    }

    /**
     * The request body exactly as it crossed the wire — bytes, not a decoded string, so a wire-shape change that left the
     * {@code orderHash} alone cannot pass for a byte-identical retry (element 03 RULE-12).
     */
    private RequestMatcher captured() {
        return request -> sent.add(((MockClientHttpRequest) request).getBodyAsBytes());
    }

    private void answers(int status) {
        fulfilment.expect(requestTo(ORDERS))
                .andRespond(answered(status, """
                        {"processingId": "OP-2026-0002", "state": "pending"}"""));
    }

    private static String pointOrderBody() {
        return """
                {
                  "orderHash": "sha256:4d0a7e19",
                  "placedAt": "2026-11-26T15:52:31Z",
                  "lines": [{"productNumber": "75423", "name": "%s", "quantity": 1}],
                  "delivery": {"methodCode": "ALLEGRO_ONE_BOX",
                               "location": {"kind": "PICKUP_POINT", "pointId": "KRA01M"}},
                  "payment": {"methodCode": "PAY_DEFERRED"},
                  "invoicing": {"buyerName": "Jan Kowalski", "nip": null,
                                "address": {"street": "ul. Mineralna 5A", "city": "Kraków",
                                            "postalCode": "30-001", "country": "PL"}}
                }""".formatted(OrderFixture.X_WING_NAME);
    }

    private static String addressOrderBody() {
        return """
                {
                  "orderHash": "%s",
                  "placedAt": "2026-11-26T15:52:31Z",
                  "lines": [{"productNumber": "75423", "name": "%s", "quantity": 1}],
                  "delivery": {"methodCode": "COURIER",
                               "location": {"kind": "ADDRESS",
                                            "address": {"street": "ul. Mineralna 5", "city": "Kraków",
                                                        "postalCode": "30-001", "country": "PL"}}},
                  "payment": {"methodCode": "PAY_DEFERRED"},
                  "invoicing": {"buyerName": "Jan Kowalski", "nip": null,
                                "address": {"street": "ul. Mineralna 5", "city": "Kraków",
                                            "postalCode": "30-001", "country": "PL"}}
                }""".formatted(anAddressOrder().orderHash(), OrderFixture.X_WING_NAME);
    }

    private void givenAToken() {
        fulfilment.expect(requestTo(OrderIntakeTest.FULFILMENT + "/token"))
                .andRespond(withSuccess("""
                        {"access_token": "t0ken", "expires_in": 300, "token_type": "Bearer"}""",
                        MediaType.APPLICATION_JSON));
    }

    private static DefaultResponseCreator answered(int status, String body) {
        return withStatus(HttpStatusCode.valueOf(status)).contentType(MediaType.APPLICATION_JSON).body(body);
    }

    private static void responded(HttpExchange exchange, String body) throws IOException {
        byte[] answer = body.getBytes(UTF_8);
        exchange.getResponseHeaders().add(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE);
        exchange.sendResponseHeaders(200, answer.length);
        exchange.getResponseBody().write(answer);
        exchange.close();
    }

    private static void heldOpen(CountDownLatch held, HttpExchange exchange) {
        try {
            held.await(5, TimeUnit.SECONDS);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
        exchange.close();
    }

    /**
     * The instant the token's lifetime is counted from, moved by the test: the only way to observe a cache that expires
     * without waiting for it.
     */
    private static final class SteppingClock extends Clock {

        private Instant now = Instant.parse("2026-11-26T10:00:00Z");

        void advance(Duration by) {
            now = now.plus(by);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }
}
