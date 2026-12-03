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

/**
 * {@code GET /search} over the real chain, against the four steps of {@code prototypes/search-api.prove.md} (element 11): the query
 * echoed with its count surfaced, a facet narrowing the set to the provider's own number and echoed in {@code applied[]}, a
 * combination that matched nothing refused under that URL, and a query with no text refused rather than widened.
 *
 * <p>The body is element 05's {@code ResultSet}, the same one the category route answers — the difference is the query and the facet
 * column, not the object (element 10 RULE-1) — so these steps assert the same shape with a non-empty {@code query} and
 * {@code applied[]}.
 */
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

    /** Step 1: the query is answered with its counts, echoed back as the customer typed it. */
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

    /** Step 2: a facet narrows the set, keeps the provider's count and is echoed with the group it belongs to (RULE-1, RULE-4). */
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

    /** Step 3: nothing matched is an error under that URL carrying what was applied, not an empty list (RULE-2). */    @Test
    void refusesACombinationWithNoResults() throws Exception {
        MockHttpServletResponse response = read(get("/search").param("q", "iPhone charger")
                .param("stan", "używane").param("page", "1"));

        assertThat(response.getStatus()).isEqualTo(404);
        JsonAssert.assertThat(HttpFixture.body(response)).isExactlyLike("""
                { "error": "NO_RESULTS", "applied": [ { "group": "Stan", "value": "używane" } ] }""");
    }

    /** Step 4: no text is refused, because a query widened to "everything" answers a question nobody asked (RULE-3). */
    @Test
    void refusesAQueryWithNoText() throws Exception {
        MockHttpServletResponse response = read(get("/search").param("q", "").param("page", "1"));

        assertThat(response.getStatus()).isEqualTo(422);
        JsonAssert.assertThat(HttpFixture.body(response)).isExactlyLike("""
                { "error": "QUERY_REQUIRED" }""");
        assertThat(PROVIDER.reads()).isZero();
    }

    /**
     * A facet stated with no value selects nothing: it is not echoed in {@code applied[]}, it is not sent to the provider as a
     * selection, and the answer is the full set rather than the empty one an empty selection would narrow to (RULE-1).
     */
    @Test
    void ignoresAFacetStatedWithNoValue() throws Exception {
        MockHttpServletResponse response = read(get("/search").param("q", "iPhone charger")
                .param("stan", "").param("page", "1"));

        assertThat(response.getStatus()).isEqualTo(200);
        JsonAssert.assertThat(HttpFixture.body(response)).hasFieldsLike("""
                { "total": 2000, "applied": [] }""");
    }

    /** The route is in the matrix too: without the scope the answer is the bare {@code 401} and no provider is read. */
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
