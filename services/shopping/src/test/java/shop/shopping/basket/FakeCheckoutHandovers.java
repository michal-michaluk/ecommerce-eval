package shop.shopping.basket;

import java.util.ArrayList;
import java.util.List;

import shop.shopping.handover.CheckoutHandover;
import shop.shopping.handover.CheckoutHandovers;
import shop.shopping.handover.Handover;
import shop.shopping.handover.HandoverFixture;

class FakeCheckoutHandovers implements CheckoutHandovers {

    final List<Handover> accepted = new ArrayList<>();

    @Override
    public CheckoutHandover accept(Handover handover) {
        accepted.add(handover);
        return HandoverFixture.aCheckoutHandover(handover.handoverId(), handover.revision(), "CO-" + accepted.size());
    }
}
