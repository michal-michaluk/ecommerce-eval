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

/**
 * The provider's wire as this slice reads it — one transport, its refusal code and its money text — shared by the three reads of
 * element 09 so none of them owns an HTTP type and none of them states the same rule twice.
 *
 * <p><strong>Three answers and no fourth.</strong> {@code 200} is the route's body. A {@code 404} carrying the refusal code the
 * caller expects is the absence that caller's port declares — {@code OFFER_NOT_FOUND} for an offer, {@code NO_CONFIGURATION} for a
 * country (element 09 RULE-2) — and it is read from the body because the provider is not this service: its refusals are
 * {@code {"code": …}} while ours are {@code {"error": …}} (C9), so the code is the fact and the status only the envelope. Anything
 * else — another status, another code, a body that does not read, no answer within the read timeout — is {@link
 * ProviderUnreadable}.
 *
 * <p><strong>One strict mapper, derived from the process mapper.</strong> A property the provider states and no read models is a
 * loud failure rather than a silently dropped field (D24, {@code json.single-mapper}): the derived mapper is the one
 * {@link JsonConfiguration#OBJECT_MAPPER} with {@code FAIL_ON_UNKNOWN_PROPERTIES} turned on, so this slice reads one JSON dialect
 * and refuses what it did not expect instead of ignoring it.
 *
 * <p><strong>No retry and no cache.</strong> One call per read, bounded by the two configured timeouts: a blind retry hides the
 * outage that caused it, and freshness is the caller's decision (Q23, D25).
 */
@Component
final class ProviderHttpClient {

    /**
     * The provider's money text carries an amount and no currency — element 04's field table states it as {@code PLN} with two
     * decimals ({@code "85,67"}) — so the currency is the contract's and never this adapter's opinion.
     */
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

    /**
     * The same transport over a caller's own HTTP client — the one seam a test drives without a socket.
     *
     * @param http     the client every read of this slice uses
     * @param settings the {@code browsing.provider.*} block
     * @return the wire the three adapters read through
     */
    static ProviderHttpClient over(RestClient http, BrowsingConfiguration.ProviderProperties settings) {
        return new ProviderHttpClient(http, settings);
    }

    /**
     * The one client the three adapters share, bounded by the two configured timeouts: the connect timeout on the JDK client and
     * the read timeout on the request factory.
     *
     * @param settings the {@code browsing.provider.*} block
     * @return the HTTP client of the provider's four routes
     */
    static RestClient httpClientOf(BrowsingConfiguration.ProviderProperties settings) {
        HttpClient client = HttpClient.newBuilder().connectTimeout(settings.connectTimeout()).build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(client);
        factory.setReadTimeout(settings.readTimeout());
        return RestClient.builder().requestFactory(factory).build();
    }

    /**
     * Reads a route whose contract names an absence: {@code 200} is its body, the {@code 404} carrying {@code absenceCode} is
     * empty, and everything else is a read that failed.
     *
     * @param route       the route below the configured base URL, its query already encoded
     * @param absenceCode the refusal code element 09 states for this route's absence
     * @return the body, or empty when the provider refuses the thing that was asked for
     */
    Optional<String> answered(String route, String absenceCode) {
        Answer answer = get(route);
        if (answer.status() == REFUSED && absenceCode.equals(refusalCodeOf(answer))) {
            return Optional.empty();
        }
        return Optional.of(bodyOf(answer, route));
    }

    /**
     * Reads a route whose contract names no absence — the two result-set answers state a set or refuse nothing (element 09
     * §Contract, RULE-6).
     *
     * @param route the route below the configured base URL, its query already encoded
     * @return the body the provider answered
     */
    String body(String route) {
        return bodyOf(get(route), route);
    }

    /**
     * The provider's body as one model record, mapped strictly: a property the record does not hold is a read that failed, never
     * a field that disappeared.
     *
     * @param body the body the provider answered
     * @param type the record the route's body is
     * @param <T>  the record's type
     * @return the body as that record
     */
    <T> T mapped(String body, Class<T> type) {
        try {
            return STRICT.readValue(body, type);
        } catch (JacksonException unreadable) {
            throw new ProviderUnreadable(Reason.refused, "the provider answered a body this read does not model, "
                    + unreadable.getOriginalMessage(), unreadable);
        }
    }

    /**
     * The provider's amount as this service's one money type: {@code "85,67"} is {@code 85,67 zł}, carried in the fine unit
     * {@link Money#fineUnitsPer} states ({@code 85670}), with no rounding of its own.
     *
     * @param stated the amount as the provider writes it, a decimal comma and two places
     * @return that amount in the provider's currency
     */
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

    /**
     * One value of a query, escaped the way the golden requests spell it ({@code q=iPhone+charger}, element 09 §Contract).
     *
     * @param value the value as stated
     * @return the value as a query parameter
     */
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

    /**
     * The configured fault, applied before a socket is opened: a refused or an unanswered call is an observation about the
     * provider, so the golden failure is reachable without a provider that fails on demand.
     */
    private void refuseWhenFaulted(String route) {
        switch (fault) {
            case none, priceChanged -> {
            }
            case unreadable -> throw new ProviderUnreadable(Reason.refused, "the provider refuses the call to GET " + route);
            case unavailable -> throw new ProviderUnreadable(Reason.unanswered, "the provider never answers GET " + route);
        }
    }

    /**
     * The provider's own refusal code, read as a tree rather than as a record: its second key is the value the route was asked
     * about — {@code offer_number} for an offer, {@code country} for a configuration — while the code is the only fact this slice
     * acts on (element 09 RULE-2).
     */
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

    /**
     * One answer of the provider as it arrives: the status, and the body as far as it reads.
     *
     * @param status the status the provider answered with
     * @param body   the body, absent when the answer carries none
     */
    private record Answer(int status, String body) {
    }
}
