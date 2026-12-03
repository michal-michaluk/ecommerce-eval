package shop.shopping.browsing;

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
import shop.shopping.JsonAssert;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/**
 * {@code GET /catalog/{categoryId}} over the real chain — the security matrix, the adapter, the strict mapper and the one advice —
 * against the five steps of {@code prototypes/catalog-api.prove.md} (element 10): the result set of element 05 with its counts, the
 * page past the end refused rather than clamped, the unknown order that falls back and says so, the page size override the answer
 * states, and the caller without the scope refused before any read.
 *
 * <p>The provider is {@link ProviderHttpFixture}'s socket, so the bodies are the contract's own and the assertion is on the status
 * and the body only.
 */
@IntegrationTest
class CatalogControllerTest {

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

    /** Step 1: the body is the {@code ResultSet} and it carries the counts the page surface renders (RULE-1). */
    @Test
    void answersACategoryWithTheResultSetAndItsCounts() throws Exception {
        MockHttpServletResponse response = category("/catalog/elektronika?page=1&sort=relevance");

        assertThat(response.getStatus()).isEqualTo(200);
        JsonAssert.assertThat(HttpFixture.body(response)).hasFieldsLike("""
                {
                  "query": null,
                  "total": 2000,
                  "page": 1,
                  "page_size": 60,
                  "pages": 34,
                  "sort": "relevance",
                  "state": "listed",
                  "applied": [],
                  "item_count": 2
                }""");
    }

    /** Step 2: a page the set does not reach is refused with both numbers, never clamped to the last page (RULE-2). */
    @Test
    void refusesAPagePastTheEnd() throws Exception {
        MockHttpServletResponse response = category("/catalog/elektronika?page=99");

        assertThat(response.getStatus()).isEqualTo(404);
        JsonAssert.assertThat(HttpFixture.body(response))
                .isExactlyLike("""
                        { "error": "PAGE_OUT_OF_RANGE", "page": 99, "pages": 34 }""");
    }

    /** Step 3: an order this slice does not know is no error — it falls back and the answer says so (RULE-3). */
    @Test
    void statesTheFallbackOfAnUnknownSortKey() throws Exception {
        MockHttpServletResponse response = category("/catalog/elektronika?page=1&sort=most-liked");

        assertThat(response.getStatus()).isEqualTo(200);
        JsonAssert.assertThat(HttpFixture.body(response)).hasFieldsLike("""
                { "sort": "relevance", "state": "listed_default_order", "page": 1 }""");
    }

    /** Step 4: {@code page_size} is server configuration, and a request that overrides it is answered with the override (RULE-5). */
    @Test
    void answersAPageSizeOverride() throws Exception {
        MockHttpServletResponse response = category("/catalog/elektronika?page=1&page_size=120");

        assertThat(response.getStatus()).isEqualTo(200);
        JsonAssert.assertThat(HttpFixture.body(response)).hasFieldsLike("""
                { "page_size": 120, "pages": 17, "page": 1, "total": 2000 }""");
    }

    /** Step 5: the scope is demanded before the handler runs, so the provider is never asked (RULE-4). */    @Test
    void refusesACallerWithoutTheScopeBeforeAnyRead() throws Exception {
        MockHttpServletResponse response = HttpFixture.anonymous(mvc, get("/catalog/elektronika?page=1"));

        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(response.getContentAsString()).isEmpty();
        assertThat(PROVIDER.reads()).isZero();
    }

    /**
     * A page that is no number, a page below the first and a page size below one are the framework's {@code 400} — the status
     * {@code http.framework-status} keeps for a request the envelope describes — and never an uncoded {@code 500}.
     */
    @Test
    void answersAnUnusablePageOrSizeWithTheFrameworksRefusal() throws Exception {
        assertThat(category("/catalog/elektronika?page=abc").getStatus()).isEqualTo(400);
        assertThat(category("/catalog/elektronika?page=0").getStatus()).isEqualTo(400);
        assertThat(category("/catalog/elektronika?page=1&page_size=0").getStatus()).isEqualTo(400);
    }

    private MockHttpServletResponse category(String route) throws Exception {
        return HttpFixture.asCustomer(mvc, customer, get(route));
    }
}
