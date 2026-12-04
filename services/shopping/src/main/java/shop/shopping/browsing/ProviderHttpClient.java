package shop.shopping.browsing;

import java.math.BigDecimal;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import shop.shopping.browsing.ProviderUnreadable.Reason;
import shop.shopping.money.Money;
import shop.shopping.tools.JsonConfiguration;

import static org.springframework.http.MediaType.APPLICATION_JSON;

@Component
final class ProviderHttpClient {

    private static final String CURRENCY = "PLN";

    private static final int ANSWERED = 200;

    private static final int REFUSED = 404;

    private static final String CODE = "code";

    private static final ObjectMapper STRICT = JsonConfiguration.OBJECT_MAPPER.rebuild()
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, true)
            .build();

    private final RestClient http;

    private final String baseUrl;

    private final ProviderFault fault;

    @Autowired
    ProviderHttpClient(BrowsingConfiguration.ProviderProperties settings) {
        this(httpClientOf(settings), settings);
    }

    private ProviderHttpClient(RestClient http, BrowsingConfiguration.ProviderProperties settings) {
        this.http = http;
        this.baseUrl = settings.baseUrl();
        this.fault = settings.fault();
    }

    static ProviderHttpClient over(RestClient http, BrowsingConfiguration.ProviderProperties settings) {
        return new ProviderHttpClient(http, settings);
    }

    static RestClient httpClientOf(BrowsingConfiguration.ProviderProperties settings) {
        HttpClient client = HttpClient.newBuilder().connectTimeout(settings.connectTimeout()).build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(client);
        factory.setReadTimeout(settings.readTimeout());
        return RestClient.builder().requestFactory(factory).build();
    }

    Optional<String> answered(String route, String absenceCode) {
        Answer answer = get(route);
        if (answer.status() == REFUSED && absenceCode.equals(refusalCodeOf(answer))) {
            return Optional.empty();
        }
        return Optional.of(bodyOf(answer, route));
    }

    String body(String route) {
        return bodyOf(get(route), route);
    }

    <T> T mapped(String body, Class<T> type) {
        try {
            return STRICT.readValue(body, type);
        } catch (JacksonException unreadable) {
            throw new ProviderUnreadable(Reason.refused, "the provider answered a body this read does not model, "
                    + unreadable.getOriginalMessage(), unreadable);
        }
    }

    static Money amountOf(String stated) {
        try {
            long amount = new BigDecimal(stated.replace(',', '.'))
                    .multiply(BigDecimal.valueOf(Money.fineUnitsPer(CURRENCY)))
                    .longValueExact();
            return new Money(amount, CURRENCY);
        } catch (NumberFormatException | ArithmeticException noMoney) {
            throw new ProviderUnreadable(Reason.refused, "the provider states the amount " + stated
                    + ", which is no amount of " + CURRENCY, noMoney);
        }
    }

    static String encoded(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private static String bodyOf(Answer answer, String route) {
        if (answer.status() == ANSWERED && answer.body() != null && !answer.body().isBlank()) {
            return answer.body();
        }
        throw new ProviderUnreadable(Reason.refused, "the provider answered " + answer.status() + " to GET " + route);
    }

    private Answer get(String route) {
        refuseWhenFaulted(route);
        try {
            return http.get()
                    .uri(baseUrl + route)
                    .accept(APPLICATION_JSON)
                    .exchange((request, response) -> new Answer(response.getStatusCode().value(),
                            response.bodyTo(String.class)));
        } catch (RestClientException didNotAnswer) {
            throw new ProviderUnreadable(Reason.unanswered, "the provider did not answer GET " + route, didNotAnswer);
        }
    }

    private void refuseWhenFaulted(String route) {
        switch (fault) {
            case none, priceChanged -> {
            }
            case unreadable -> throw new ProviderUnreadable(Reason.refused, "the provider refuses the call to GET " + route);
            case unavailable -> throw new ProviderUnreadable(Reason.unanswered, "the provider never answers GET " + route);
        }
    }

    private static String refusalCodeOf(Answer answer) {
        try {
            JsonNode refusal = STRICT.readTree(answer.body() == null ? "" : answer.body());
            JsonNode code = refusal.path(CODE);
            return code.isString() ? code.stringValue() : "";
        } catch (JacksonException unreadable) {
            throw new ProviderUnreadable(Reason.refused, "the provider refused with a body this read does not model",
                    unreadable);
        }
    }

    private record Answer(int status, String body) {
    }
}
