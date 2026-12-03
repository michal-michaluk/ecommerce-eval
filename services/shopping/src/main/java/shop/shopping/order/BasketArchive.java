package shop.shopping.order;

/**
 * Consumer-side contract of the order's last write on the basket: what the checkout slice makes the basket slice do once an
 * order is accepted, asked in the basket's own language (element 03 RULE-11, D23).
 *
 * <p>The port lives in {@code order/}, among the shared model packages both slices may read: the basket slice implements it and
 * the checkout slice injects it, so neither names the other's type (Q-03-5, element 15 §Change list). Its signature is a value
 * object only — the basket the order closed, the checkout that closed it and when — because the basket's {@code archived} state
 * lives in a package-private enum this slice may not name.
 *
 * <p>It is a command that answers whether it closed the basket: {@code true} when this call wrote {@code archived}, {@code false}
 * when the basket already was, so a retry is a no-op the caller can recognise (element 03 RULE-11, Q-03-5). A refusal never
 * archives the basket, {@code ordered} does.
 */
public interface BasketArchive {

    /**
     * Closes the customer's basket, which is the terminal state a completed checkout leaves behind.
     *
     * @param basket the basket the order closed, the checkout that closed it and the instant it became {@code ordered}
     * @return {@code true} when this call archived it, {@code false} when it already was archived
     */
    boolean archive(ArchivedBasket basket);
}
