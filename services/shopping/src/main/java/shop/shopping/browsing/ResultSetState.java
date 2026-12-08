package shop.shopping.browsing;

enum ResultSetState {

    listed,

    listed_default_order,

    refused_page_out_of_range,

    error_no_results;

    boolean refused() {
        return this == refused_page_out_of_range || this == error_no_results;
    }
}
