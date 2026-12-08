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

    static FulfilmentOrderIntakeClient over(RestClient http,
            FulfilmentIntakeConfiguration.FulfilmentProperties settings, Clock clock) {
        return new FulfilmentOrderIntakeClient(http, settings, clock);
    }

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

    private RestClient.RequestBodySpec handover(String bearer, Order order) {
        return http.post()
                .uri(ordersUrl)
                .contentType(APPLICATION_JSON)
                .accept(APPLICATION_JSON)
                .header(HttpHeaders.AUTHORIZATION, bearer)
                .body(Handover.of(order));
    }

    private String bearer() {
        try {
            return "Bearer " + token.value();
        } catch (RestClientException refused) {
            throw new ShoppingException(ShoppingException.Error.FULFILMENT_UNAVAILABLE, refused,
                    "the token endpoint issued no token");
        }
    }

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

    private static String codeOf(int status) {
        return status == CONFLICT ? ORDER_HASH_CONFLICT : REQUEST_REJECTED;
    }

    private static List<String> missingOf(Answer answer) {
        return answer == null || answer.missing() == null ? List.of() : List.copyOf(answer.missing());
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    record Handover(String orderHash, String placedAt, List<OrderLine> lines, Delivery delivery, OrderPayment payment,
            OrderInvoicing invoicing) {

        static Handover of(Order order) {
            return new Handover(order.orderHash(), order.placedAt().toString(), order.lines(),
                    Delivery.of(order.delivery()), order.payment(), order.invoicing());
        }

        record Delivery(String methodCode, Location location) {

            static Delivery of(OrderDelivery delivery) {
                return new Delivery(delivery.methodCode(), Location.of(delivery.location()));
            }
        }

        @JsonInclude(JsonInclude.Include.NON_NULL)
        record Location(String kind, String pointId, Address address) {

            static Location of(OrderLocation location) {
                return new Location(location.kind().name(), location.pointId(), location.address());
            }
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Answer(String processingId, String state, List<String> missing) {
    }
}
