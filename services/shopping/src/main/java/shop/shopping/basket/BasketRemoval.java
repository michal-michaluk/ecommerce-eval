package shop.shopping.basket;

import java.util.Objects;

enum BasketRemoval {

    item,

    selection,

    all;

    void removeFrom(BasketEditor basket, String offerId) {
        Objects.requireNonNull(basket, "basket");
        switch (this) {
            case item -> basket.removeItem(Objects.requireNonNull(offerId, "offerId"));
            case selection -> basket.removeSelectedItems();
            case all -> basket.removeEverything();
        }
    }
}
