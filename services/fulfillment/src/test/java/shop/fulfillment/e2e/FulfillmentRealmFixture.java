package shop.fulfillment.e2e;

import dasniko.testcontainers.keycloak.KeycloakContainer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.reactive.function.BodyInserters;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import reactor.core.publisher.Mono;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Objects;

public final class FulfillmentRealmFixture {

    private static final Logger log = LoggerFactory.getLogger(FulfillmentRealmFixture.class);

    private static final String REALM = "iot";
    private static final String CLIENT_SECRET = "secret";
    private static final String REALM_DOCUMENT = "/iot-realm.json";
    private static final String ADMIN_REALMS = "/admin/realms";

    private static final Map<String, String> CLIENTS = Map.of(
            "employee", "fulfillment-employee-client",
            "other-employee", "fulfillment-employee-client",
            "resolver", "fulfillment-resolver-client",
            "customer", "fulfillment-customer-client",
            "shopping", "shopping-service-client");

    private static final KeycloakContainer KEYCLOAK = startKeycloak();
    private static final WebClient API = WebClient.create(KEYCLOAK.getAuthServerUrl());

    private FulfillmentRealmFixture() {
    }

    public static String issuer() {
        return KEYCLOAK.getAuthServerUrl() + "/realms/" + REALM;
    }

    public static void installRealm() {
        String administrator = administratorToken();
        removeRealm(administrator);
        admin(administrator).post()
                .uri(ADMIN_REALMS)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(realmDocument())
                .retrieve()
                .toBodilessEntity()
                .block();
        log.info("realm {} installed from {}", REALM, REALM_DOCUMENT);
    }

    public static String token(String username) {
        TokenResponse token = API.post()
                .uri("/realms/{realm}/protocol/openid-connect/token", REALM)
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(BodyInserters.fromFormData("grant_type", "password")
                        .with("client_id", clientOf(username))
                        .with("client_secret", CLIENT_SECRET)
                        .with("username", username)
                        .with("password", username))
                .retrieve()
                .bodyToMono(TokenResponse.class)
                .block();
        return Objects.requireNonNull(token, "token of " + username).access_token();
    }

    private static String clientOf(String username) {
        return CLIENTS.getOrDefault(username, "fulfillment-" + username + "-client");
    }

    private static String administratorToken() {
        TokenResponse token = API.post()
                .uri("/realms/master/protocol/openid-connect/token")
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(BodyInserters.fromFormData("grant_type", "password")
                        .with("client_id", "admin-cli")
                        .with("username", KEYCLOAK.getAdminUsername())
                        .with("password", KEYCLOAK.getAdminPassword()))
                .retrieve()
                .bodyToMono(TokenResponse.class)
                .block();
        return Objects.requireNonNull(token, "administrator token").access_token();
    }

    private static void removeRealm(String administrator) {
        admin(administrator).delete()
                .uri(ADMIN_REALMS + "/{realm}", REALM)
                .retrieve()
                .toBodilessEntity()
                .onErrorResume(WebClientResponseException.NotFound.class, absent -> Mono.empty())
                .block();
    }

    private static WebClient admin(String administrator) {
        return API.mutate().defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + administrator).build();
    }

    private static String realmDocument() {
        try (InputStream document = new ClassPathResource(REALM_DOCUMENT).getInputStream()) {
            return new String(document.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException unreadable) {
            throw new UncheckedIOException("cannot read " + REALM_DOCUMENT, unreadable);
        }
    }

    private static KeycloakContainer startKeycloak() {
        KeycloakContainer keycloak = new KeycloakContainer().withReuse(true);
        keycloak.start();
        log.info("keycloak started at {}", keycloak.getAuthServerUrl());
        return keycloak;
    }

    record TokenResponse(String access_token) {
    }
}
