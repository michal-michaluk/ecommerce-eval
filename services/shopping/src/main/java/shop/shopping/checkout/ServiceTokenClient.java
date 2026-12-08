package shop.shopping.checkout;

import java.time.Clock;
import java.time.Duration;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.springframework.http.MediaType;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

import shop.shopping.error.ShoppingException;

final class ServiceTokenClient {

    private static final Duration SAFETY_MARGIN = Duration.ofSeconds(30);

    private static final String GRANT_TYPE = "client_credentials";

    private static final String SCOPE = "shopping-service";

    private final RestClient http;

    private final FulfilmentIntakeConfiguration.FulfilmentProperties settings;

    private final Clock clock;

    private volatile ServiceToken cached;

    ServiceTokenClient(RestClient http, FulfilmentIntakeConfiguration.FulfilmentProperties settings, Clock clock) {
        this.http = http;
        this.settings = settings;
        this.clock = clock;
    }

    String value() {
        ServiceToken token = cached;
        if (token == null || !token.usableAt(clock.instant())) {
            token = mint();
            cached = token;
        }
        return token.value();
    }

    private ServiceToken mint() {
        TokenAnswer answer = http.post()
                .uri(settings.tokenUri())
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(credentials())
                .retrieve()
                .body(TokenAnswer.class);
        if (answer == null || answer.accessToken() == null || answer.accessToken().isBlank()) {
            throw new ShoppingException(ShoppingException.Error.FULFILMENT_UNAVAILABLE,
                    "the token endpoint stated no access token");
        }
        return new ServiceToken(answer.accessToken(), clock.instant().plus(lifetimeOf(answer)));
    }

    private MultiValueMap<String, String> credentials() {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", GRANT_TYPE);
        form.add("client_id", settings.clientId());
        form.add("client_secret", settings.clientSecret());
        form.add("scope", SCOPE);
        return form;
    }

    private static Duration lifetimeOf(TokenAnswer answer) {
        Duration lifetime = Duration.ofSeconds(answer.expiresIn() == null ? 0 : answer.expiresIn())
                .minus(SAFETY_MARGIN);
        return lifetime.isNegative() ? Duration.ZERO : lifetime;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record TokenAnswer(@JsonProperty("access_token") String accessToken, @JsonProperty("expires_in") Integer expiresIn) {
    }
}
