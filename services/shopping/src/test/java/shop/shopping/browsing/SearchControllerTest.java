package shop.shopping.browsing;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import shop.shopping.HttpFixture;
import shop.shopping.IntegrationTest;
import shop.shopping.JsonAssert;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

@IntegrationTest
class SearchControllerTest {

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
    void answersAQueryWithItsCountSurfaced() throws Exception {
        MockHttpServletResponse response = read(get("/search").param("q", "iPhone charger")
                .param("page", "1").param("sort", "relevance"));

        assertThat(response.getStatus()).isEqualTo(200);
        JsonAssert.assertThat(HttpFixture.body(response)).hasFieldsLike("""
                {
                  "query": "iPhone charger",
                  "total": 2000,
                  "page": 1,
                  "pages": 34,
                  "sort": "relevance",
                  "state": "listed",
                  "applied": []
                }""");
    }

    @Test
    void narrowsWithAFacetAndCarriesItsOwnCount() throws Exception {
        MockHttpServletResponse response = read(get("/search").param("q", "iPhone charger")
                .param("stan", "nowe").param("page", "1"));

        assertThat(response.getStatus()).isEqualTo(200);
        JsonAssert.assertThat(HttpFixture.body(response)).hasFieldsLike("""
                {
                  "query": "iPhone charger",
                  "total": 1916,
                  "pages": 32,
                  "page_size": 60,
                  "state": "listed",
                  "applied": [ { "group": "Stan", "value": "nowe" } ]
                }""");
    }

    @Test
    void refusesACombinationWithNoResults() throws Exception {
        MockHttpServletResponse response = read(get("/search").param("q", "iPhone charger")
                .param("stan", "używane").param("page", "1"));

        assertThat(response.getStatus()).isEqualTo(404);
        JsonAssert.assertThat(HttpFixture.body(response)).isExactlyLike("""
                { "error": "NO_RESULTS", "applied": [ { "group": "Stan", "value": "używane" } ] }""");
    }

    @Test
    void refusesAQueryWithNoText() throws Exception {
        MockHttpServletResponse response = read(get("/search").param("q", "").param("page", "1"));

        assertThat(response.getStatus()).isEqualTo(422);
        JsonAssert.assertThat(HttpFixture.body(response)).isExactlyLike("""
                { "error": "QUERY_REQUIRED" }""");
        assertThat(PROVIDER.reads()).isZero();
    }

    @Test
    void ignoresAFacetStatedWithNoValue() throws Exception {
        MockHttpServletResponse response = read(get("/search").param("q", "iPhone charger")
                .param("stan", "").param("page", "1"));

        assertThat(response.getStatus()).isEqualTo(200);
        JsonAssert.assertThat(HttpFixture.body(response)).hasFieldsLike("""
                { "total": 2000, "applied": [] }""");
    }

    @Test
    void refusesACallerWithoutTheScopeBeforeAnyRead() throws Exception {
        MockHttpServletResponse response = HttpFixture.anonymous(mvc,
                get("/search").param("q", "iPhone charger").param("page", "1"));

        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(response.getContentAsString()).isEmpty();
        assertThat(PROVIDER.reads()).isZero();
    }

    private MockHttpServletResponse read(MockHttpServletRequestBuilder request) throws Exception {
        return HttpFixture.asCustomer(mvc, customer, request);
    }
}
