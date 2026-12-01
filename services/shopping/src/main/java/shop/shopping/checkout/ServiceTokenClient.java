package shop.shopping.checkout;

import java.time.Clock;
import java.time.Duration;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.springframework.http.MediaType;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

import shop.shopping.kernel.ShoppingException;

/**
 * The one place a {@code SCOPE_shopping-service} token is minted and kept (element 12 §Obtaining the scope, Q13, D45).
 *
 * <p><strong>Client-credentials against the client the realm already has.</strong> One flag flips
 * {@code shopping-service-client} from "only a password grant" to a service account, so this service obtains a token by itself:
 * no password grant, no new client, no new user, and one identity for the token hop and the order hop. The credentials arrive
 * from {@code checkout.fulfilment.*} — the deployment states the secret, this repository never does — and the scope is asked for
 * by name, so the token carries {@code SCOPE_shopping-service} because this call states it and not because a realm's default
 * client scopes happen to include it.
 *
 * <p><strong>Minted once, used until it is nearly spent.</strong> The token is cached and re-minted only when the clock reaches
 * {@link ServiceToken#usableUntil()}, so two confirms in a row make one token request and a burst of checkouts makes none. The
 * cache is per process and lives no longer than the token: nothing is persisted, nothing is shared with another pod, and a
 * restart simply mints again — a token is a credential, not a fact worth storing.
 *
 * <p><strong>A failed mint is the port's own refusal.</strong> No answer, a rejected client, a body that states no token — all
 * three are {@code FULFILMENT_UNAVAILABLE}, the code the credential carve-out names (D38): the fault is ours, so the checkout
 * stays {@code confirmed} and the identical retry succeeds once the credential is right.
 */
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

    /**
     * The bearer to present now: the cached token while it is still usable, a freshly minted one otherwise.
     *
     * @return the {@code Authorization: Bearer} value's token, never a blank one
     */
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

    /** The token's own lifetime less the margin; a lifetime inside the margin is no cache at all, so it is minted again. */
    private static Duration lifetimeOf(TokenAnswer answer) {
        Duration lifetime = Duration.ofSeconds(answer.expiresIn() == null ? 0 : answer.expiresIn())
                .minus(SAFETY_MARGIN);
        return lifetime.isNegative() ? Duration.ZERO : lifetime;
    }

    /**
     * The token endpoint's answer as it arrives: the bearer and how many seconds it lives, both named as OAuth 2.0 names them
     * and both optional on the wire — an absent lifetime mints a token this client never reuses.
     *
     * @param accessToken the bearer, absent when the endpoint refused the client
     * @param expiresIn   the seconds the bearer is valid for, absent when the endpoint states none
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    record TokenAnswer(@JsonProperty("access_token") String accessToken, @JsonProperty("expires_in") Integer expiresIn) {
    }
}
