package shop.shopping.basket;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import shop.shopping.delivery.DeliveryRates;
import shop.shopping.delivery.DeliveryTimeConfiguration;
import shop.shopping.delivery.DeliveryTimeConfigurationFixture;
import shop.shopping.delivery.DeliveryTimeConfigurationRead;
import shop.shopping.handover.CheckoutHandovers;

/**
 * Element 07's estimate as the basket's tests hold it, in the two shapes a test needs: the estimate alone over the seeded
 * {@code delivery-time-configuration}, and the primary port answering real dates through it.
 *
 * <p>It is a fixture of its own because the ports and the estimate are different things to state: a test about the pull builds a
 * service whose shipments state {@code NO_LEG_DATA}, and a test about a date names the configuration instead. Both live here so
 * {@link BasketFixture} keeps to the aggregate's vocabulary.
 */
public class BasketEstimateFixture {

    private BasketEstimateFixture() {
    }

    /**
     * The estimate over the document a test names — the calculation walks it, so the answer is element 07's own.
     *
     * @param configuration the {@code delivery-time-configuration} the date is walked with
     * @param offers        the catalog the pull read, which also answers where an offer ships from
     * @param now           the instant the probe falls back to when the deployment ignores {@code confirm_at}
     * @param honoured      whether the deployment honours a stated {@code confirm_at}
     * @return the estimate
     */
    public static ShipmentEstimates anEstimateOf(DeliveryTimeConfiguration configuration, OfferCatalog offers,
            Instant now, boolean honoured) {
        return new ShipmentEstimates(country -> Optional.of(configuration), offers, aProbe(now, honoured));
    }

    /**
     * The estimate over a read a test states itself — an outage, an unconfigured country, a document with one lane.
     *
     * @param read     the port the estimate asks for the country's configuration
     * @param offers   the catalog the pull read
     * @param now      the instant the probe falls back to
     * @param honoured whether the deployment honours a stated {@code confirm_at}
     * @return the estimate
     */
    public static ShipmentEstimates anEstimateFromRead(DeliveryTimeConfigurationRead read, OfferCatalog offers,
            Instant now, boolean honoured) {
        return new ShipmentEstimates(read, offers, aProbe(now, honoured));
    }

    /** The same estimate over element 09's seeded document, which is the one the provider answers. */
    public static ShipmentEstimates anEstimateOfTheSeededConfiguration(OfferCatalog offers, Instant now,
            boolean honoured) {
        return anEstimateOf(DeliveryTimeConfigurationFixture.theSeededConfiguration(), offers, now, honoured);
    }

    /**
     * The estimate of a deployment that states no configuration at all: every shipment states {@code NO_LEG_DATA}, and the pull
     * keeps its rows — which is what a test about the pull wants.
     *
     * @param offers the catalog the pull read
     * @param now    the instant the probe falls back to
     * @return the estimate
     */
    public static ShipmentEstimates anEstimateWithoutConfiguration(OfferCatalog offers, Instant now) {
        return new ShipmentEstimates(country -> Optional.empty(), offers, aProbe(now, false));
    }

    /**
     * The primary port answering real dates: the seeded configuration, the offers' own warehouses and the service's own clock.
     *
     * @param now       the instant the estimate counts from
     * @param baskets   the fake storage
     * @param offers    the catalog the pull read, and the fulfilment the estimate reads with it
     * @param checkouts the recording handover port
     * @return the primary port
     */
    public static BasketService aServiceDatedAt(Instant now, FakeBasketRepository baskets, OfferCatalog offers,
            CheckoutHandovers checkouts) {
        return new BasketService(baskets, BasketFixture.aBasketCurrency(),
                new BasketPriceCalculation(DeliveryRates.defaultRates()),
                anEstimateOfTheSeededConfiguration(offers, now, false), offers, checkouts,
                Clock.fixed(now, ZoneOffset.UTC));
    }

    private static ConfirmAt aProbe(Instant now, boolean honoured) {
        return new ConfirmAt(Clock.fixed(now, ZoneOffset.UTC), honoured);
    }
}
