package shop.shopping;

import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.http.HttpHeaders;
import org.springframework.retry.annotation.EnableRetry;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.annotation.web.configurers.AuthorizeHttpRequestsConfigurer;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;

import java.time.Clock;

import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.PATCH;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.security.config.http.SessionCreationPolicy.STATELESS;
import static org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher.pathPattern;

@Configuration
@EnableScheduling
@EnableRetry
@EnableJpaRepositories(considerNestedRepositories = true)
class AppConfiguration {

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    @Bean
    SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        return http
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(STATELESS))
                .authorizeHttpRequests(auth -> customersOfTheBasket(auth).anyRequest().denyAll())
                .exceptionHandling(rejections -> rejections
                        .authenticationEntryPoint(unauthenticated())
                        .accessDeniedHandler(denied()))
                .oauth2ResourceServer(oauth2 -> oauth2.jwt(Customizer.withDefaults()))
                .build();
    }

    private static AuthorizeHttpRequestsConfigurer<HttpSecurity>.AuthorizationManagerRequestMatcherRegistry customersOfTheBasket(
            AuthorizeHttpRequestsConfigurer<HttpSecurity>.AuthorizationManagerRequestMatcherRegistry auth) {
        return auth
                .requestMatchers(pathPattern("/actuator/health/**")).permitAll()
                .requestMatchers(pathPattern("/actuator/info")).permitAll()
                .requestMatchers(pathPattern("/error")).permitAll()
                .requestMatchers(pathPattern("/actuator/**")).authenticated()
                .requestMatchers(pathPattern(GET, "/catalog/**")).hasAuthority(Scopes.CUSTOMER)
                .requestMatchers(pathPattern(GET, "/search")).hasAuthority(Scopes.CUSTOMER)
                .requestMatchers(pathPattern(GET, "/offers/**")).hasAuthority(Scopes.CUSTOMER)
                .requestMatchers(pathPattern(GET, "/baskets")).hasAuthority(Scopes.CUSTOMER)
                .requestMatchers(pathPattern(GET, "/baskets/{basketId}")).hasAuthority(Scopes.CUSTOMER)
                .requestMatchers(pathPattern(PATCH, "/baskets/{basketId}/items")).hasAuthority(Scopes.CUSTOMER)
                .requestMatchers(pathPattern(PATCH, "/baskets/{basketId}/items/{offerId}")).hasAuthority(Scopes.CUSTOMER)
                .requestMatchers(pathPattern(PATCH, "/baskets/{basketId}/selection")).hasAuthority(Scopes.CUSTOMER)
                .requestMatchers(pathPattern(PATCH, "/baskets/{basketId}/checkout")).hasAuthority(Scopes.CUSTOMER)
                .requestMatchers(pathPattern(GET, "/checkouts/{basketId}")).hasAuthority(Scopes.CUSTOMER)
                .requestMatchers(pathPattern(PATCH, "/checkouts/{basketId}/delivery")).hasAuthority(Scopes.CUSTOMER)
                .requestMatchers(pathPattern(PATCH, "/checkouts/{basketId}/recipient")).hasAuthority(Scopes.CUSTOMER)
                .requestMatchers(pathPattern(POST, "/checkouts/{basketId}/confirmation")).hasAuthority(Scopes.CUSTOMER);
    }

    private static AuthenticationEntryPoint unauthenticated() {
        return (request, response, failure) -> {
            response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        };
    }

    private static AccessDeniedHandler denied() {
        return (request, response, failure) -> response.setStatus(HttpServletResponse.SC_FORBIDDEN);
    }
}
