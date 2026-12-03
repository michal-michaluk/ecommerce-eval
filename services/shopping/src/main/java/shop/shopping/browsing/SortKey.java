package shop.shopping.browsing;

import java.util.stream.Stream;

/**
 * The order a listing can be asked in — element 05's four keys, spelled as the request spells them: {@code relevance},
 * {@code price_asc}, {@code price_desc}, {@code newest}.
 *
 * <p><strong>An unknown key is not an error.</strong> A request naming an order this slice does not know is answered in
 * {@link #defaultKey()} — the capture's {@code trafność: największa} — and the answer says so in
 * {@link ResultSetState#listed_default_order} (RULE-5, element 10 RULE-3). Ordering never changes a total: the provider's count is
 * the set's, whichever order it is walked in.
 *
 * <p><strong>A request naming no order accepts the default.</strong> Absence is not a disagreement, so {@code sort=} omitted is
 * {@code listed}; only a <em>name</em> this slice does not know is the fallback, which is why {@link #appliedTo(String)} asks about
 * the request's own words rather than about the key that was picked.
 */
enum SortKey {

    relevance,

    price_asc,

    price_desc,

    newest;

    /** The order the capture shows and the one every fallback lands on (RULE-5). */
    static SortKey defaultKey() {
        return relevance;
    }

    /**
     * The order the answer applies: the key the request states, or the default when it states none or one this slice does not
     * know.
     *
     * @param stated the request's own sort key, absent when it states none
     * @return the key the answer is ordered by, never absent
     */
    static SortKey of(String stated) {
        return Stream.of(values()).filter(key -> key.named(stated)).findFirst().orElse(defaultKey());
    }

    /**
     * Whether the answer applies the request's own order — the one fact that separates {@code listed} from
     * {@code listed_default_order} (RULE-5).
     *
     * <p>An absent key and an empty one ({@code ?sort=}) are both a request that named no order, and both read as {@code listed}: the
     * customer did not argue with the default. Only a <em>name</em> this slice does not know is the fallback, which is the one thing
     * {@code listed_default_order} says out loud.
     *
     * @param stated the request's own sort key, absent or empty when it states none
     * @return false exactly when the request named a key this slice does not know, so the answer fell back to the default
     */
    boolean appliedTo(String stated) {
        return stated == null || stated.isBlank() || named(stated);
    }

    private boolean named(String stated) {
        return stated != null && name().equals(stated.strip());
    }
}
