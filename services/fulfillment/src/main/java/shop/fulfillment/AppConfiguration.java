package shop.fulfillment;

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
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.security.config.http.SessionCreationPolicy.STATELESS;
import static org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher.pathPattern;

@Configuration
@EnableScheduling
@EnableRetry
@EnableJpaRepositories(considerNestedRepositories = true)
class AppConfiguration {

    private static final String EMPLOYEE = "SCOPE_fulfillment-employee";
    private static final String RESOLVER = "SCOPE_fulfillment-resolver";
    private static final String CUSTOMER = "SCOPE_fulfillment-customer";
    private static final String SHOPPING = "SCOPE_shopping-service";

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    @Bean
    SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        return http
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(STATELESS))
                .authorizeHttpRequests(auth -> scopesOfElement11(auth).anyRequest().denyAll())
                .exceptionHandling(rejections -> rejections
                        .authenticationEntryPoint(unauthenticated())
                        .accessDeniedHandler(denied()))
                .oauth2ResourceServer(oauth2 -> oauth2.jwt(Customizer.withDefaults()))
                .build();
    }

    private static AuthorizeHttpRequestsConfigurer<HttpSecurity>.AuthorizationManagerRequestMatcherRegistry scopesOfElement11(
            AuthorizeHttpRequestsConfigurer<HttpSecurity>.AuthorizationManagerRequestMatcherRegistry auth) {
        return processingReads(processingCommands(ordersAndActuator(auth)));
    }

    private static AuthorizeHttpRequestsConfigurer<HttpSecurity>.AuthorizationManagerRequestMatcherRegistry ordersAndActuator(
            AuthorizeHttpRequestsConfigurer<HttpSecurity>.AuthorizationManagerRequestMatcherRegistry auth) {
        return auth
                .requestMatchers(pathPattern("/actuator/health/**")).permitAll()
                .requestMatchers(pathPattern("/actuator/info")).permitAll()
                .requestMatchers(pathPattern("/error")).permitAll()
                .requestMatchers(pathPattern("/actuator/**")).authenticated()
                .requestMatchers(pathPattern(POST, "/orders")).hasAuthority(SHOPPING)
                .requestMatchers(pathPattern("/orders")).hasAuthority(EMPLOYEE);
    }

    private static AuthorizeHttpRequestsConfigurer<HttpSecurity>.AuthorizationManagerRequestMatcherRegistry processingCommands(
            AuthorizeHttpRequestsConfigurer<HttpSecurity>.AuthorizationManagerRequestMatcherRegistry auth) {
        return auth
                .requestMatchers(pathPattern(POST, "/processing/{processingId}/assignment"))
                .hasAuthority(EMPLOYEE)
                .requestMatchers(pathPattern(POST, "/processing/{processingId}/positions/{productNumber}"))
                .hasAuthority(EMPLOYEE)
                .requestMatchers(pathPattern(POST, "/processing/{processingId}/packing"))
                .hasAuthority(EMPLOYEE)
                .requestMatchers(pathPattern(POST, "/processing/{processingId}/readiness"))
                .hasAuthority(EMPLOYEE)
                .requestMatchers(pathPattern(POST, "/processing/{processingId}/issues"))
                .hasAuthority(EMPLOYEE)
                .requestMatchers(pathPattern(POST, "/processing/{processingId}/hold/resume"))
                .hasAnyAuthority(EMPLOYEE, RESOLVER);
    }

    private static AuthorizeHttpRequestsConfigurer<HttpSecurity>.AuthorizationManagerRequestMatcherRegistry processingReads(
            AuthorizeHttpRequestsConfigurer<HttpSecurity>.AuthorizationManagerRequestMatcherRegistry auth) {
        return auth
                .requestMatchers(pathPattern(GET, "/issues"))
                .hasAuthority(RESOLVER)
                .requestMatchers(pathPattern(GET, "/processing/{processingId}/pick-list"))
                .hasAuthority(EMPLOYEE)
                .requestMatchers(pathPattern(GET, "/processing/{processingId}/pick-workstation"))
                .hasAuthority(EMPLOYEE)
                .requestMatchers(pathPattern(GET, "/processing/{processingId}/documents/label"))
                .hasAuthority(EMPLOYEE)
                .requestMatchers(pathPattern(GET, "/processing/{processingId}/state"))
                .hasAuthority(CUSTOMER)
                .requestMatchers(pathPattern(GET, "/processing/{processingId}"))
                .hasAnyAuthority(EMPLOYEE, RESOLVER);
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
