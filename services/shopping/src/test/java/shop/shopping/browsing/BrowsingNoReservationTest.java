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

/**
 * Element 15 RULE-1 as the wire shows it: none of the three routes a customer reads before buying reserves anything — the provider
 * double receives reads and nothing else. It is the runtime half of the basket's own {@code noReservationOperations} rule, which
 * holds the same statement about declarations; this one holds it about traffic.
 *
 * <p>A reservation would have to be a call the provider can tell apart from a read: another verb, or a path no page reads. Both are
 * refused here, and the ledger is asserted to carry the four reads the three pages actually need, so the check cannot pass by
 * counting an empty list.
 */
@IntegrationTest
class BrowsingNoReservationTest {

    /** Element 09 step 1's offer, the one the provider double serves. */
    private static final String OFFER = "17215270927";

    /** The shape the basket's ArchUnit rule forbids in this context, read here against the requests that left it. */
    private static final Pattern RESERVATION_SHAPED = Pattern.compile("(?i).*reserve.*");

    /** The one verb every answer of element 09's provider is served under. */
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
