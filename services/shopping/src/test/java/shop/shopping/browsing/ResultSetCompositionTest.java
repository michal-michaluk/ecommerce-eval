package shop.shopping.browsing;

import java.util.List;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import shop.shopping.money.Money;
import shop.shopping.offer.ItemAvailability;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Element 05 as the table {@code prototypes/result-set.prove.md} states it: the five families of the document — paging (5 cases),
 * facets (4), ordering (5), result item (4) and one row per product (3) — <strong>21 cases, one row here for one case there</strong>,
 * and every row asserts every column of its family's expected table.
 *
 * <p>Three families go through {@link ResultSetComposition}, because what they prove is the arithmetic and the states the
 * composition owns: the page count derived from a total at a page size, the page past the end refused instead of clamped, a facet
 * narrowing the set while its count stays the provider's, and an order the slice does not know falling back without touching the
 * total. Nothing is stubbed to get there: each row builds the page {@link ProviderResultSetClient} would have mapped — total, facets,
 * offers — and the answer is the composition's.
 *
 * <p>The two row families are asserted on the row itself, and that is the honest place for them: element 09's result-set items carry
 * an offer number, a title, a price and an availability and nothing else, so a photo, an other-options hint, a seller count and a
 * variant count are element 05's own facts — {@link ResultItem} states them, and {@link ResultItem#affordance()} is what keeps four
 * sellers of one product on one row instead of four. The {@code rows} column of the last family is asserted on the answer, where a
 * page of one product carries one row.
 *
 * <p>The tests outside the table pin what a row cannot: that the table is the document's own twenty-one cases, that the page size the
 * answer states is the deployment's 60 unless the request overrides it, and that the two contradictions the answer's invariants
 * forbid — a count that disagrees with the rows, a refusal that carries one — are refused where the answer is built.
 */
class ResultSetCompositionTest {

    @ParameterizedTest
    @MethodSource("theRowsOfPaging")
    void derivesThePagesAndRefusesThePagePastTheEnd(PagingRow row) {
        ResultSet answer = ResultSetFixture.theAnswerOf(row);

        assertThat(answer.state()).as("case #%d state", row.caseNumber()).isEqualTo(row.state());
        assertThat(answer.pages()).as("case #%d pages", row.caseNumber()).isEqualTo(row.pages());
        assertThat(answer.itemCount()).as("case #%d item_count", row.caseNumber()).isEqualTo(row.itemCount());
        assertThat(answer.items()).as("case #%d rows", row.caseNumber()).hasSize(row.itemCount());
    }

    @ParameterizedTest
    @MethodSource("theRowsOfFacets")
    void narrowsTheSetWithTheProvidersOwnCounts(FacetRow row) {
        ResultSet answer = ResultSetFixture.theAnswerOf(row);

        assertThat(answer.total()).as("case #%d result_count", row.caseNumber()).isEqualTo(row.resultCount());
        assertThat(answer.state()).as("case #%d state", row.caseNumber()).isEqualTo(row.state());
        assertThat(ResultSetFixture.statusOf(answer.state())).as("case #%d http_status", row.caseNumber()).isEqualTo(row.httpStatus());
        assertThat(answer.applied()).as("case #%d applied", row.caseNumber()).containsExactlyElementsOf(row.applied());
        assertThat(answer.facets()).as("case #%d facet counts", row.caseNumber())
                .containsExactlyElementsOf(ResultSetFixture.theFacetsOf(row.resultCount()));
    }

    @ParameterizedTest
    @MethodSource("theRowsOfOrdering")
    void ordersThePageWithoutTouchingTheTotal(OrderingRow row) {
        ResultSet answer = ResultSetFixture.theAnswerOf(row);

        assertThat(answer.sort()).as("case #%d order", row.caseNumber()).isEqualTo(row.order());
        assertThat(answer.total()).as("case #%d total", row.caseNumber()).isEqualTo(ResultSetFixture.THE_TOTAL);
        assertThat(answer.state()).as("case #%d state", row.caseNumber()).isEqualTo(row.state());
    }

    @ParameterizedTest
    @MethodSource("theRowsOfTheResultItem")
    void statesWhichMustShowsTheRowCarries(ItemRow row) {
        ResultItem item = ResultSetFixture.theRowOf(row);

        assertThat(item.complete()).as("case #%d complete", row.caseNumber()).isEqualTo(row.complete());
        assertThat(item.missing()).as("case #%d missing", row.caseNumber()).containsExactlyElementsOf(row.missing());
    }

    @ParameterizedTest
    @MethodSource("theRowsOfOneRowPerProduct")
    void keepsOneRowPerProductAndNamesItsOfferAffordance(ProductRow row) {
        ResultSet answer = ResultSetFixture.theAnswerOfTheOneOfferPage();

        assertThat(answer.items()).as("case #%d rows — one per product, never one per seller or variant", row.caseNumber())
                .hasSize(1);
        assertThat(ResultSetFixture.theRowOf(row).affordance()).as("case #%d affordance", row.caseNumber()).isEqualTo(row.affordance());
    }

    @Test
    void carriesOneRowPerCaseOfTheDocument() {
        assertThat(ResultSetFixture.theRowsOfPaging()).as("paging family").hasSize(5);
        assertThat(ResultSetFixture.theRowsOfFacets()).as("facets family").hasSize(4);
        assertThat(ResultSetFixture.theRowsOfOrdering()).as("ordering family").hasSize(5);
        assertThat(ResultSetFixture.theRowsOfTheResultItem()).as("result item family").hasSize(4);
        assertThat(ResultSetFixture.theRowsOfOneRowPerProduct()).as("one row per product family").hasSize(3);
    }

    @Test
    void statesThePageSizeTheAnswerUsed() {
        ResultSet answer = ResultSetComposition.defaultComposition()
                .compose(ResultSetFixture.aQuery(null, 1, 120),
                        ResultSetFixture.aPage(ResultSetFixture.THE_TOTAL,
                                ResultSetFixture.theFacetsOf(ResultSetFixture.THE_TOTAL), 120));

        assertThat(answer.pageSize()).as("the request's override").isEqualTo(120);
        assertThat(answer.pages()).as("2 000 at 120 a page").isEqualTo(17);
        assertThat(ResultSetComposition.defaultComposition().pageSize()).as("the seeded page size").isEqualTo(60);
    }

    /**
     * The gap the provider's page leaves open, made executable: element 09's offers state no photo and no other-options hint, so the
     * row element 05 composes from them states both as missing rather than printing a {@code false} that reads like a fact — while the
     * two facts the page does state, the offer's identity and its place in the provider's order, are carried (element 01 RULE-4).
     */
    @Test
    void statesTheMustShowsTheProvidersPageDoesNotCarry() {
        ResultItem row = ResultSetFixture.theAnswerOfTheOneOfferPage().items().getFirst();

        assertThat(row.offerNumber()).as("the row links to its offer").isEqualTo(ResultSetFixture.THE_OFFER_NUMBER);
        assertThat(row.position()).as("the first row of the page").isEqualTo(1);
        assertThat(row.complete()).as("a row the wire states no photo and no other options for").isFalse();
        assertThat(row.missing()).containsExactly(ResultItem.Missing.photo, ResultItem.Missing.other_options);
        assertThat(row.affordance()).as("one seller, no variant count on the wire").isNull();
    }

    @Test
    void refusesAnAnswerThatContradictsItself() {
        assertThatThrownBy(ResultSetFixture::anItemCountThatDisagreesWithTheRows).as("a count of rows the page does not carry")
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("exactly the rows it lists");
        assertThatThrownBy(ResultSetFixture::aRefusalThatCarriesARow).as("a refusal with a row")
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("carries no rows");
        assertThatThrownBy(ResultSetFixture::aListedPageTheSetDoesNotReach).as("a listed page outside the set")
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("exists within the set");
        assertThatThrownBy(ResultSetFixture::aPageCountThatIsNotDerived).as("a page count of its own")
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("derived from the total and the page size");
    }

    static Stream<PagingRow> theRowsOfPaging() {
        return ResultSetFixture.theRowsOfPaging();
    }

    static Stream<FacetRow> theRowsOfFacets() {
        return ResultSetFixture.theRowsOfFacets();
    }

    static Stream<OrderingRow> theRowsOfOrdering() {
        return ResultSetFixture.theRowsOfOrdering();
    }

    static Stream<ItemRow> theRowsOfTheResultItem() {
        return ResultSetFixture.theRowsOfTheResultItem();
    }

    static Stream<ProductRow> theRowsOfOneRowPerProduct() {
        return ResultSetFixture.theRowsOfOneRowPerProduct();
    }

    /**
     * The document's rows, its example page and the two states its tables never show, as one factory per fact — no assertion
     * assembles an answer by hand, and every page here is shaped the way {@link ProviderResultSetClient} maps one.
     */
    public static final class ResultSetFixture {

        static final int THE_TOTAL = 2000;

        static final int THE_SEEDED_PAGE_SIZE = 60;

        static final String THE_QUERY = "iPhone charger";

        static final String THE_TITLE = "Ładowarka sieciowa DDOO 25W USB-C do Apple z kablem 1,5 m";

        static final String THE_OFFER_NUMBER = "17215270927";

        static final Money THE_PRICE = new Money(5900, "PLN");

        private static final int THE_OFFERS_ON_A_PAGE = 60;

        private ResultSetFixture() {
        }

        static Stream<PagingRow> theRowsOfPaging() {
            return Stream.of(
                    new PagingRow(1, 1, THE_TOTAL, 34, 60, ResultSetState.listed),
                    new PagingRow(2, 2, THE_TOTAL, 34, 60, ResultSetState.listed),
                    new PagingRow(3, 34, THE_TOTAL, 34, 20, ResultSetState.listed),
                    new PagingRow(4, 35, THE_TOTAL, 34, 0, ResultSetState.refused_page_out_of_range),
                    new PagingRow(5, 1, 0, 0, 0, ResultSetState.error_no_results));
        }

        static Stream<FacetRow> theRowsOfFacets() {
            AppliedFacet nowe = new AppliedFacet("Stan", "nowe");
            AppliedFacet price = new AppliedFacet("Cena (zł)", "25 zł do 50 zł");
            AppliedFacet odnowione = new AppliedFacet("Stan", "odnowione");
            return Stream.of(
                    new FacetRow(1, List.of(), THE_TOTAL, ResultSetState.listed, 200),
                    new FacetRow(2, List.of(nowe), 1916, ResultSetState.listed, 200),
                    new FacetRow(3, List.of(nowe, price), 353, ResultSetState.listed, 200),
                    new FacetRow(4, List.of(odnowione), 0, ResultSetState.error_no_results, 404));
        }

        static Stream<OrderingRow> theRowsOfOrdering() {
            return Stream.of(
                    new OrderingRow(1, "relevance", SortKey.relevance, ResultSetState.listed),
                    new OrderingRow(2, "price_asc", SortKey.price_asc, ResultSetState.listed),
                    new OrderingRow(3, "price_desc", SortKey.price_desc, ResultSetState.listed),
                    new OrderingRow(4, "newest", SortKey.newest, ResultSetState.listed),
                    new OrderingRow(5, "unknown-key", SortKey.relevance, ResultSetState.listed_default_order));
        }

        static Stream<ItemRow> theRowsOfTheResultItem() {
            return Stream.of(
                    new ItemRow(1, true, true, THE_PRICE, true, List.of()),
                    new ItemRow(2, true, false, THE_PRICE, false, List.of(ResultItem.Missing.other_options)),
                    new ItemRow(3, false, true, THE_PRICE, false, List.of(ResultItem.Missing.photo)),
                    new ItemRow(4, true, true, null, false, List.of(ResultItem.Missing.price)));
        }

        static Stream<ProductRow> theRowsOfOneRowPerProduct() {
            return Stream.of(
                    new ProductRow(1, 1, null, null),
                    new ProductRow(2, 4, null, "zobacz 4 oferty"),
                    new ProductRow(3, null, 14, "dostępne warianty"));
        }

        /** A category listing of one page: the query is absent and the page size is the deployment's (RULE-1). */
        static ResultSet theAnswerOf(PagingRow row) {
            return ResultSetComposition.defaultComposition()
                    .compose(aQuery(null, row.page(), null), aPage(row.total(), theFacetsOf(row.total()), offersOn(row)));
        }

        /** A query page: the text and the applied facets are the customer's, the count is the provider's (RULE-2, element 11 RULE-1). */
        static ResultSet theAnswerOf(FacetRow row) {
            return ResultSetComposition.defaultComposition()
                    .compose(aQuery(THE_QUERY, 1, null, "relevance", row.applied()),
                            aPage(row.resultCount(), theFacetsOf(row.resultCount()), row.resultCount() > 0 ? 1 : 0));
        }

        static ResultSet theAnswerOf(OrderingRow row) {
            return ResultSetComposition.defaultComposition()
                    .compose(aQuery(THE_QUERY, 1, null, row.sort(), List.of()),
                            aPage(THE_TOTAL, theFacetsOf(THE_TOTAL), THE_OFFERS_ON_A_PAGE));
        }

        /** One product, sold once: the page element 09 answers and the rows column reads (RULE-6). */
        static ResultSet theAnswerOfTheOneOfferPage() {
            return ResultSetComposition.defaultComposition().compose(aQuery(null, 1, null), aPageOfTheOneOffer());
        }

        /** The capture's own five facet rows while the set holds offers, and none when it holds none (element 09 step 8). */
        static List<Facet> theFacetsOf(int total) {
            return total == 0 ? List.of() : List.of(
                    new Facet("Stan", "nowe", 1916),
                    new Facet("Stan", "jak nowe", 61),
                    new Facet("Stan", "używane", 19),
                    new Facet("Stan", "uszkodzone", 4),
                    new Facet("Cena (zł)", "25 zł do 50 zł", 353));
        }

        static ResultSetQuery aQuery(String query, int page, Integer pageSize) {
            return aQuery(query, page, pageSize, "relevance", List.of());
        }

        static ResultSetQuery aQuery(String query, int page, Integer pageSize, String sort, List<AppliedFacet> applied) {
            return new ResultSetQuery(query, page, pageSize, sort, applied);
        }

        static ListedPage aPage(int total, List<Facet> facets, int count) {
            return new ListedPage(null, total, 1, "relevance", facets, offers(count));
        }

        /** The capture's own offer, as element 09's catalog page states one. */
        static ListedPage aPageOfTheOneOffer() {
            return new ListedPage(null, THE_TOTAL, 1, "relevance", theFacetsOf(THE_TOTAL), List.of(anOffer()));
        }

        static ListedPage.Offer anOffer() {
            return new ListedPage.Offer(THE_OFFER_NUMBER, THE_TITLE, THE_PRICE, ItemAvailability.available);
        }

        static int statusOf(ResultSetState state) {
            return state.refused() ? 404 : 200;
        }

        static ResultItem theRowOf(ItemRow row) {
            return new ResultItem(THE_OFFER_NUMBER, 1, THE_TITLE, row.photo(), row.otherOptions(), row.price(),
                    ItemAvailability.available, null, null);
        }

        static ResultItem theRowOf(ProductRow row) {
            return new ResultItem(THE_OFFER_NUMBER, 1, THE_TITLE, true, true, THE_PRICE, ItemAvailability.available,
                    row.sellers(), row.variants());
        }

        /**
         * How many offers the provider's page carries, which is not always the count the case states: a set with offers answers a full
         * page except on its last one (RULE-1), and the refusal case is handed a full page on purpose — the answer must drop it rather
         * than reprint the last page's rows.
         */
        private static int offersOn(PagingRow row) {
            if (row.state().refused()) {
                return THE_OFFERS_ON_A_PAGE;
            }
            return row.total() == THE_TOTAL ? Math.min(THE_SEEDED_PAGE_SIZE, row.itemCount()) : row.itemCount();
        }

        private static List<ListedPage.Offer> offers(int count) {
            return IntStream.rangeClosed(1, count)
                    .mapToObj(number -> new ListedPage.Offer("%012d".formatted(number), THE_TITLE, THE_PRICE,
                            ItemAvailability.available))
                    .toList();
        }

        static ResultSet anItemCountThatDisagreesWithTheRows() {
            return new ResultSet(null, THE_TOTAL, 1, THE_SEEDED_PAGE_SIZE, 34, SortKey.relevance, List.of(), List.of(),
                    List.of(aCompleteRow()), 60, ResultSetState.listed);
        }

        static ResultSet aRefusalThatCarriesARow() {
            return new ResultSet(null, THE_TOTAL, 99, THE_SEEDED_PAGE_SIZE, 34, SortKey.relevance, List.of(), List.of(),
                    List.of(aCompleteRow()), 1, ResultSetState.refused_page_out_of_range);
        }

        private static ResultItem aCompleteRow() {
            return new ResultItem(THE_OFFER_NUMBER, 1, THE_TITLE, true, true, THE_PRICE, ItemAvailability.available, 1,
                    null);
        }

        static ResultSet aListedPageTheSetDoesNotReach() {
            return new ResultSet(null, THE_TOTAL, 99, THE_SEEDED_PAGE_SIZE, 34, SortKey.relevance, List.of(), List.of(),
                    List.of(), 0, ResultSetState.listed);
        }

        static ResultSet aPageCountThatIsNotDerived() {
            return new ResultSet(null, THE_TOTAL, 1, THE_SEEDED_PAGE_SIZE, 6, SortKey.relevance, List.of(), List.of(),
                    List.of(), 0, ResultSetState.listed);
        }
    }

    /** One paging case: the page asked for, the provider's total, the page count derived, the items carried and the state. */
    record PagingRow(int caseNumber, int page, int total, int pages, int itemCount, ResultSetState state) {
    }

    /**
     * One facets case: the selection, the count surfaced, the state, and the code the route answers with — the state turned into an
     * answer here, because no route exists yet.
     */
    record FacetRow(int caseNumber, List<AppliedFacet> applied, int resultCount, ResultSetState state, int httpStatus) {
    }

    /** One ordering case: the key the request states in its own words, the order applied and the state. */
    record OrderingRow(int caseNumber, String sort, SortKey order, ResultSetState state) {
    }

    /** One result-item case: the three must-shows a provider may or may not state, and what RULE-4 makes of it. */
    record ItemRow(int caseNumber, Boolean photo, Boolean otherOptions, Money price, boolean complete,
            List<ResultItem.Missing> missing) {
    }

    /** One product case: how many offers and variants the listing counts, and the one row's affordance. */
    record ProductRow(int caseNumber, Integer sellers, Integer variants, String affordance) {
    }
}
