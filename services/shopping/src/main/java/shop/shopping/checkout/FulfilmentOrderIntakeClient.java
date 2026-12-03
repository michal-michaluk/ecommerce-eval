package shop.shopping.checkout;

import java.net.http.HttpClient;
import java.time.Clock;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import shop.shopping.customer.Address;
import shop.shopping.error.ShoppingException;
import shop.shopping.order.Intake;
import shop.shopping.order.Order;
import shop.shopping.order.OrderDelivery;
import shop.shopping.order.OrderInvoicing;
import shop.shopping.order.OrderLine;
import shop.shopping.order.OrderLocation;
import shop.shopping.order.OrderPayment;

import static org.springframework.http.MediaType.APPLICATION_JSON;

/**
 * The one adapter behind {@link OrderIntake}: fulfilment's {@code POST /orders} translated into this slice's vocabulary, and
 * nothing else (element 12 §{@code What we send}, §Answers).
 *
 * <p>It translates, it never decides. The body is the frozen {@link Order}'s content and no more — no price, no total, no
 * currency, no seller, no checkout id, no order number (element 06 RULE-5, RULE-12) — and every answer becomes either an
 * {@link Intake} or one of the port's two refusals, so no HTTP type, status or header leaves this class.
 *
 * <p><strong>One call, bounded and never repeated.</strong> No retry inside the request, no scheduled retry, no outbox: a blind
 * retry hides the outage that caused it and multiplies the load, while the customer's next confirm re-sends a byte-identical
 * body and is safe by {@code orderHash} (element 12 §Timeout, blocking and retries). The connect and read timeouts are the two
 * configured values, applied to the one {@link HttpClient} both hops share.
 *
 * <p><strong>Answers, by kind</strong> (element 12 §Answers, D38):
 *
 * <ul>
 *   <li>{@code 201} — {@link Intake} with {@code duplicate: false}; {@code 200} with {@code duplicate: true}, the replay of a
 *       stored {@code orderHash} (fulfilment RULE-2);</li>
 *   <li>{@code 422} — {@code FULFILMENT_REFUSED} carrying {@code ORDER_INCOMPLETE} and the components fulfilment named;
 *       {@code 409} — the same refusal carrying {@code ORDER_HASH_CONFLICT}; any other {@code 4xx} — the same refusal carrying
 *       {@code REQUEST_REJECTED}: a definite answer, so the checkout returns to {@code open};</li>
 *   <li>{@code 401}/{@code 403} — {@code FULFILMENT_UNAVAILABLE}: our credential is wrong, which no data of the customer's can
 *       repair, so the checkout stays {@code confirmed} (the one carve-out from D38, Q13);</li>
 *   <li>a timeout, an I/O failure, a {@code 5xx}, or an acceptance whose body states no processing — {@code FULFILMENT_UNAVAILABLE}:
 *       the outcome is unknown, so only an identical retry is allowed.</li>
 * </ul>
 *
 * <p><strong>The status decides, the body only details.</strong> The answer is read leniently, so an unreadable body on a
 * definite {@code 4xx} is still that refusal — never an unknown outcome, which would hold the checkout {@code confirmed} for a
 * page nobody can parse.
 */
@Component
final class FulfilmentOrderIntakeClient implements OrderIntake {

    private static final String ORDERS = "/orders";

    private static final int CREATED = 201;

    private static final int REPLAYED = 200;

    private static final int BAD_REQUEST = 400;

    private static final int UNAUTHORIZED = 401;

    private static final int FORBIDDEN = 403;

    private static final int CONFLICT = 409;

    private static final int UNPROCESSABLE_CONTENT = 422;

    private static final int SERVER_ERROR = 500;

    private static final String ORDER_INCOMPLETE = "ORDER_INCOMPLETE";

    private static final String ORDER_HASH_CONFLICT = "ORDER_HASH_CONFLICT";

    private static final String REQUEST_REJECTED = "REQUEST_REJECTED";

    private final RestClient http;

    private final String ordersUrl;

    private final ServiceTokenClient token;

    @Autowired
    FulfilmentOrderIntakeClient(FulfilmentIntakeConfiguration.FulfilmentProperties settings, Clock clock) {
        this(httpClient(settings), settings, clock);
    }

    private FulfilmentOrderIntakeClient(RestClient http, FulfilmentIntakeConfiguration.FulfilmentProperties settings,
            Clock clock) {
        this.http = http;
        this.ordersUrl = settings.baseUrl() + ORDERS;
        this.token = new ServiceTokenClient(http, settings, clock);
    }

    /**
     * The same adapter over a caller's own HTTP client — the one seam a test drives without a socket, since a wiring class may
     * not name an adapter of this slice ({@code checkoutModelDependencies}).
     *
     * @param http     the client both hops use
     * @param settings the {@code checkout.fulfilment.*} block
     * @param clock    the clock the token's lifetime is counted from
     * @return the port as the checkout reaches it
     */
    static FulfilmentOrderIntakeClient over(RestClient http,
            FulfilmentIntakeConfiguration.FulfilmentProperties settings, Clock clock) {
        return new FulfilmentOrderIntakeClient(http, settings, clock);
    }

    /**
     * The one client both hops share, bounded by the two configured timeouts: the connect timeout on the JDK client and the read
     * timeout on the request factory. Neither is a claimed SLO — they are configuration, changed without a spec change.
     *
     * @param settings the {@code checkout.fulfilment.*} block
     * @return the HTTP client of the token hop and the order hop
     */
    static RestClient httpClient(FulfilmentIntakeConfiguration.FulfilmentProperties settings) {
        HttpClient client = HttpClient.newBuilder().connectTimeout(settings.connectTimeout()).build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(client);
        factory.setReadTimeout(settings.readTimeout());
        return RestClient.builder().requestFactory(factory).build();
    }

    @Override
    public Intake accept(Order order) {
        String bearer = bearer();
        try {
            return handover(bearer, order).exchange((request, response) -> answered(
                    response.getStatusCode().value(), answerOf(response)));
        } catch (RestClientException didNotAnswer) {
            throw new ShoppingException(ShoppingException.Error.FULFILMENT_UNAVAILABLE, didNotAnswer,
                    "no answer to POST " + ordersUrl);
        }
    }

    /**
     * The one request of this port: the order as fulfilment's wire carries it, presented with the one credential.
     *
     * @param bearer the {@code Authorization} header's value, minted for both hops
     * @param order  the frozen order, re-sent unchanged on every retry
     * @return the request, its answer still unread
     */
    private RestClient.RequestBodySpec handover(String bearer, Order order) {
        return http.post()
                .uri(ordersUrl)
                .contentType(APPLICATION_JSON)
                .accept(APPLICATION_JSON)
                .header(HttpHeaders.AUTHORIZATION, bearer)
                .body(Handover.of(order));
    }

    /**
     * The bearer of the one credential both hops present. A token hop that failed is its own refusal, named as such, because
     * an operator must be able to tell a wrong credential from a fulfilment outage (Q13).
     *
     * @return the {@code Authorization} header's value
     */
    private String bearer() {
        try {
            return "Bearer " + token.value();
        } catch (RestClientException refused) {
            throw new ShoppingException(ShoppingException.Error.FULFILMENT_UNAVAILABLE, refused,
                    "the token endpoint issued no token");
        }
    }

    /**
     * The body as far as it reads. A body that is not {@code Answer} — an HTML page from a proxy, a truncated stream — is read
     * as no body at all, so the <strong>status</strong> still decides: a {@code 4xx} stays the definite refusal it is and the
     * checkout returns to {@code open} instead of being held frozen by an unreadable page (element 12 §Answers, D38).
     *
     * @param response the answer, still inside the client
     * @return its body, or {@code null} when the body does not read
     */
    private static Answer answerOf(RestClient.RequestHeadersSpec.ConvertibleClientHttpResponse response) {
        try {
            return response.bodyTo(Answer.class);
        } catch (RuntimeException unreadable) {
            return null;
        }
    }

    private static Intake answered(int status, Answer answer) {
        if (status == CREATED || status == REPLAYED) {
            return accepted(answer, status == REPLAYED);
        }
        boolean definite = status >= BAD_REQUEST && status < SERVER_ERROR
                && status != UNAUTHORIZED && status != FORBIDDEN;
        if (definite) {
            throw refused(status, answer);
        }
        throw new ShoppingException(ShoppingException.Error.FULFILMENT_UNAVAILABLE, unavailable(status));
    }

    /** What kept the outcome unknown: a rejected credential is ours to repair, anything else is fulfilment's to answer. */
    private static String unavailable(int status) {
        return status == UNAUTHORIZED || status == FORBIDDEN
                ? "it rejected our credential with " + status
                : "it answered " + status;
    }

    private static Intake accepted(Answer answer, boolean duplicate) {
        if (answer == null || isBlank(answer.processingId()) || isBlank(answer.state())) {
            throw new ShoppingException(ShoppingException.Error.FULFILMENT_UNAVAILABLE,
                    "its answer states no processing");
        }
        return new Intake(answer.processingId(), answer.state(), duplicate);
    }

    private static ShoppingException refused(int status, Answer answer) {
        return status == UNPROCESSABLE_CONTENT
                ? new ShoppingException(ShoppingException.Error.FULFILMENT_REFUSED, ORDER_INCOMPLETE, missingOf(answer))
                : new ShoppingException(ShoppingException.Error.FULFILMENT_REFUSED, codeOf(status), List.of());
    }

    /** Fulfilment's own code for the two refusals it names; everything else was refused before intake looked at the body. */
    private static String codeOf(int status) {
        return status == CONFLICT ? ORDER_HASH_CONFLICT : REQUEST_REJECTED;
    }

    private static List<String> missingOf(Answer answer) {
        return answer == null || answer.missing() == null ? List.of() : List.copyOf(answer.missing());
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    /**
     * The order as {@code POST /orders} carries it: the frozen content field by field and nothing else (element 12 §What we
     * send).
     *
     * <p>Two facts differ from the model and are stated here rather than there: {@code placedAt} crosses as the ISO-8601 instant
     * it is, because the wire has no date type, and a destination carries the kind plus <strong>exactly one</strong> payload —
     * {@code pointId} for a point, {@code address} for an address, the other absent rather than null (element 12 §What we send,
     * fulfilment {@code DeliveryLocation}). The lines, the payment and the invoicing cross as the values they already are: their
     * component names are this wire's names (element 06 §Field mapping).
     *
     * @param orderHash the identity fulfilment keys intake on, minted once (RULE-1)
     * @param placedAt  the instant the guarded action passed, reused unchanged on every retry (RULE-11)
     * @param lines     one line per product number, ascending (RULE-6)
     * @param delivery  the chosen method and its one destination (RULE-7, RULE-8)
     * @param payment   the confirmation's method code (D22)
     * @param invoicing the buyer, the optional tax id and the one address (RULE-9)
     */
    record Handover(String orderHash, String placedAt, List<OrderLine> lines, Delivery delivery, OrderPayment payment,
            OrderInvoicing invoicing) {

        static Handover of(Order order) {
            return new Handover(order.orderHash(), order.placedAt().toString(), order.lines(),
                    Delivery.of(order.delivery()), order.payment(), order.invoicing());
        }

        /**
         * How the order travels: the opaque method code and its one destination.
         *
         * @param methodCode the chosen method, verbatim
         * @param location   the point or the address, never both
         */
        record Delivery(String methodCode, Location location) {

            static Delivery of(OrderDelivery delivery) {
                return new Delivery(delivery.methodCode(), Location.of(delivery.location()));
            }
        }

        /**
         * One destination on fulfilment's wire: the kind it enumerates and the one payload that kind admits, the other absent.
         *
         * @param kind    {@code PICKUP_POINT} or {@code ADDRESS}
         * @param pointId the pick-up point, present exactly when the kind is {@code PICKUP_POINT}
         * @param address the postal address, present exactly when the kind is {@code ADDRESS}
         */
        @JsonInclude(JsonInclude.Include.NON_NULL)
        record Location(String kind, String pointId, Address address) {

            static Location of(OrderLocation location) {
                return new Location(location.kind().name(), location.pointId(), location.address());
            }
        }
    }

    /**
     * Fulfilment's body as this adapter reads it: the processing of an acceptance and the components of a refusal. Everything
     * else a body carries is ignored — {@code duplicate} is read from the status, which is the fact the status states.
     *
     * @param processingId fulfilment's reference, present on an acceptance
     * @param state        fulfilment's own state, present on an acceptance
     * @param missing      the components a {@code 422} names
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    record Answer(String processingId, String state, List<String> missing) {
    }
}
