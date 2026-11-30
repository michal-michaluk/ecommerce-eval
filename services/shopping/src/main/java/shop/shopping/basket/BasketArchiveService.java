package shop.shopping.basket;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import shop.shopping.kernel.ArchivedBasket;
import shop.shopping.kernel.BasketArchive;
import shop.shopping.kernel.ShoppingException;

/**
 * The basket slice's side of the one cross-slice port: an accepted order closes the customer's basket, and this service is the
 * only place that happens (element 03 RULE-11, D23).
 *
 * <p>It answers the port in the basket's own language: the {@link BasketEditor} decides the transition, the adapter persists
 * it, and the projection's row is refreshed in the same transaction — otherwise {@code GET /baskets} would keep answering a
 * basket the customer can no longer edit (basket element 02 §Domain rules {@code State}, element 03 RULE-11). The checkout's
 * identity and the instant it became {@code ordered} travel with the command but are not stored: the basket's terminal state is
 * its own, and nothing about the checkout belongs to this row (Q-03-5).
 *
 * <p>A repeated call writes nothing and answers {@code false}, so the retry an order needs after a failed archive is a no-op
 * rather than an error (RULE-11, Q-03-2). An identity no basket carries is the slice's own refusal, {@code BASKET_NOT_FOUND}.
 */
@Service
@Transactional
class BasketArchiveService implements BasketArchive {

    private final BasketRepository baskets;
    private final BasketsProjection projection;

    BasketArchiveService(BasketRepository baskets, BasketsProjection projection) {
        this.baskets = baskets;
        this.projection = projection;
    }

    @Override
    public boolean archive(ArchivedBasket basket) {
        BasketEditor editor = storedOrRefuse(basket.basketId());
        if (!editor.archive()) {
            return false;
        }
        recorded(editor);
        return true;
    }

    private void recorded(BasketEditor editor) {
        baskets.save(editor);
        projection.recorded(editor.toSnapshot());
    }

    private BasketEditor storedOrRefuse(String basketId) {
        return baskets.get(basketId)
                .orElseThrow(() -> new ShoppingException(ShoppingException.Error.BASKET_NOT_FOUND, basketId));
    }
}
