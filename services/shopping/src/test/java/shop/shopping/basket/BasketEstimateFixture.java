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

public class BasketEstimateFixture {

    private BasketEstimateFixture() {
    }

    public static ShipmentEstimates anEstimateOf(DeliveryTimeConfiguration configuration, OfferCatalog offers,
            Instant now, boolean honoured) {
        return new ShipmentEstimates(country -> Optional.of(configuration), offers, aProbe(now, honoured));
    }

    public static ShipmentEstimates anEstimateFromRead(DeliveryTimeConfigurationRead read, OfferCatalog offers,
            Instant now, boolean honoured) {
        return new ShipmentEstimates(read, offers, aProbe(now, honoured));
    }

    public static ShipmentEstimates anEstimateOfTheSeededConfiguration(OfferCatalog offers, Instant now,
            boolean honoured) {
        return anEstimateOf(DeliveryTimeConfigurationFixture.theSeededConfiguration(), offers, now, honoured);
    }

    public static ShipmentEstimates anEstimateWithoutConfiguration(OfferCatalog offers, Instant now) {
        return new ShipmentEstimates(country -> Optional.empty(), offers, aProbe(now, false));
    }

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
