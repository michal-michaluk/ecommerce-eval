package shop.shopping.basket;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import shop.shopping.order.ArchivedBasket;
import shop.shopping.order.BasketArchive;
import shop.shopping.error.ShoppingException;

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
