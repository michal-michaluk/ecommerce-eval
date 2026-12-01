package shop.shopping.basket;

import java.util.ArrayList;
import java.util.List;

import shop.shopping.handover.CheckoutHandover;
import shop.shopping.handover.CheckoutHandovers;
import shop.shopping.handover.Handover;
import shop.shopping.handover.HandoverFixture;

/**
 * The {@code handover} port backed by a list: what the basket handed over and how often it asked, without the checkout slice.
 *
 * <p>A basket test asserts on the payload that crossed and on the number of crossings — the second half is what proves a repeat
 * of unchanged content is not sent again (HAND-4, DoD30).
 */
class FakeCheckoutHandovers implements CheckoutHandovers {

    final List<Handover> accepted = new ArrayList<>();

    @Override
    public CheckoutHandover accept(Handover handover) {
        accepted.add(handover);
        return HandoverFixture.aCheckoutHandover(handover.handoverId(), handover.revision(), "CO-" + accepted.size());
    }
}
