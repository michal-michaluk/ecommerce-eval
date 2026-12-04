package shop.shopping.browsing;

import java.util.regex.Pattern;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import shop.shopping.HttpFixture;
import shop.shopping.IntegrationTest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

@IntegrationTest
class BrowsingNoReservationTest {

    private static final String OFFER = "17215270927";

    private static final Pattern RESERVATION_SHAPED = Pattern.compile("(?i).*reserve.*");

    private static final String READ = "GET";

    private static final ProviderHttpFixture PROVIDER = ProviderHttpFixture.starting();

    @Autowired
    WebApplicationContext context;

    MockMvc mvc;

    String customer;

    @DynamicPropertySource
    static void providerAddress(DynamicPropertyRegistry registry) {
        registry.add("browsing.provider.base-url", PROVIDER::baseUrl);
    }

    @BeforeEach
    void readsAsACustomer() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        customer = HttpFixture.aCustomer();
        PROVIDER.forgetReads();
    }

    @AfterAll
    static void stopsTheProvider() {
        PROVIDER.stop();
    }

    @Test
    void reservesNothingOnAnyReadACustomerMakesBeforeBuying() throws Exception {
        assertThat(read("/offers/" + OFFER).getStatus()).isEqualTo(200);
        assertThat(read("/catalog/elektronika?page=1").getStatus()).isEqualTo(200);
        assertThat(read("/search?q=iPhone+charger&page=1").getStatus()).isEqualTo(200);

        assertThat(PROVIDER.calls()).extracting(ProviderHttpFixture.Call::path)
                .contains("/offers/" + OFFER, "/delivery-time-configuration", "/catalog/elektronika", "/search");
        assertThat(PROVIDER.calls()).extracting(ProviderHttpFixture.Call::method).containsOnly(READ);
        assertThat(PROVIDER.calls()).extracting(ProviderHttpFixture.Call::path)
                .noneMatch(path -> RESERVATION_SHAPED.matcher(path).matches());
    }

    @Test
    void asksTheProviderForTheAnswerEachPageComposesAndNothingElse() throws Exception {
        read("/offers/" + OFFER);
        read("/catalog/elektronika?page=1");
        read("/search?q=iPhone+charger&page=1");

        assertThat(PROVIDER.calls()).containsExactlyInAnyOrder(
                new ProviderHttpFixture.Call(READ, "/offers/" + OFFER),
                new ProviderHttpFixture.Call(READ, "/delivery-time-configuration"),
                new ProviderHttpFixture.Call(READ, "/catalog/elektronika"),
                new ProviderHttpFixture.Call(READ, "/search"));
    }

    private MockHttpServletResponse read(String route) throws Exception {
        return HttpFixture.asCustomer(mvc, customer, get(route));
    }
}
