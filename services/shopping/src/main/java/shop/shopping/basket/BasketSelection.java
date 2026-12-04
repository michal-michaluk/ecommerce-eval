package shop.shopping.basket;

import java.util.Objects;

sealed interface BasketSelection {

    boolean covers(BasketItem item);

    record Item(String offerId) implements BasketSelection {

        public Item {
            Objects.requireNonNull(offerId, "offerId");
        }

        @Override
        public boolean covers(BasketItem item) {
            return item.offerId().equals(offerId);
        }
    }

    record Shipment(String seller) implements BasketSelection {

        public Shipment {
            Objects.requireNonNull(seller, "seller");
        }

        @Override
        public boolean covers(BasketItem item) {
            return item.seller().equals(seller);
        }
    }

    record All() implements BasketSelection {

        @Override
        public boolean covers(BasketItem item) {
            return true;
        }
    }
}
