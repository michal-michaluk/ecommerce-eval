package shop.shopping.basket;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

import shop.shopping.delivery.DeliveryRates;
import shop.shopping.delivery.DeliveryTimeConfigurationRead;
import shop.shopping.money.Money;
import shop.shopping.offer.OfferFulfilment;
import shop.shopping.offer.OfferObservation;
import shop.shopping.offer.OfferRecord;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties({BasketConfiguration.Settings.class, BasketConfiguration.OfferFixture.class,
        BasketConfiguration.ProbeSettings.class})
class BasketConfiguration {

    @Bean
    String basketCurrency(Settings settings) {
        return currencyCode(settings.currency());
    }

    static String currencyCode(String code) {
        String requested = Objects.requireNonNull(code, "code").trim().toUpperCase(Locale.ROOT);
        return Money.zero(requested).currency();
    }

    @Bean
    OfferCatalog offerCatalog(Clock clock, OfferFixture fixture) {
        return new FixtureOfferCatalog(clock, offeringsOf(fixture));
    }

    @Bean
    BasketPriceCalculation basketPriceCalculation(DeliveryRates rates) {
        return new BasketPriceCalculation(rates);
    }

    @Bean
    ConfirmAt confirmAt(Clock clock, ProbeSettings settings) {
        return new ConfirmAt(clock, settings.confirmAtProbe());
    }

    @Bean
    ShipmentEstimates shipmentEstimates(DeliveryTimeConfigurationRead configurations, OfferCatalog offers,
            ConfirmAt confirmAt) {
        return new ShipmentEstimates(configurations, offers, confirmAt);
    }

    @ConfigurationProperties(prefix = "basket.offer-fixture")
    record OfferFixture(List<SeededOffer> offers) {

        record SeededOffer(String id, String seller, String title, String picture, Long listPrice,
                Long currentPrice, Long discount, String currency, OfferObservation.OfferState state,
                List<StockAnswer> answers, String fault, Integer faultAfter, String warehouse, Boolean customOrder) {
        }

        record StockAnswer(String stock, Integer reads) {
        }
    }

    static List<FixtureOfferCatalog.Offering> offeringsOf(OfferFixture fixture) {
        if (fixture == null || fixture.offers() == null) {
            return List.of();
        }
        return fixture.offers().stream().map(BasketConfiguration::offeringOf).toList();
    }

    private static FixtureOfferCatalog.Offering offeringOf(OfferFixture.SeededOffer seed) {
        String offerId = stated(seed.id(), null, "id");
        FixtureOfferCatalog.Failure fault = faultOf(offerId, seed.fault());
        return new FixtureOfferCatalog.Offering(offerId, descriptionOf(offerId, seed),
                fulfilmentOf(seed),
                seed.state() == null ? OfferObservation.OfferState.onSale : seed.state(),
                stockAnswersOf(offerId, seed.answers()), fault, faultAfterOf(offerId, seed.faultAfter(), fault));
    }

    private static OfferRecord.OfferDescription descriptionOf(String offerId, OfferFixture.SeededOffer seed) {
        String currency = currencyCode(stated(seed.currency(), offerId, "currency"));
        return new OfferRecord.OfferDescription(stated(seed.seller(), offerId, "seller"),
                stated(seed.title(), offerId, "title"), stated(seed.picture(), offerId, "picture"),
                new Money(stated(seed.listPrice(), offerId, "list-price"), currency),
                new Money(stated(seed.currentPrice(), offerId, "current-price"), currency),
                new Money(stated(seed.discount(), offerId, "discount"), currency, Money.Kind.discount));
    }

    private static OfferFulfilment fulfilmentOf(OfferFixture.SeededOffer seed) {
        return seed.warehouse() == null ? null
                : new OfferFulfilment(seed.warehouse(), Boolean.TRUE.equals(seed.customOrder()));
    }

    private static List<OfferObservation.Stock> stockAnswersOf(String offerId, List<OfferFixture.StockAnswer> answers) {
        if (answers == null || answers.isEmpty()) {
            return List.of(OfferObservation.Stock.NotRead.notRead);
        }
        List<OfferObservation.Stock> queue = new ArrayList<>();
        for (OfferFixture.StockAnswer answer : answers) {
            queue.addAll(Collections.nCopies(readsOf(offerId, answer.reads()), stockOf(offerId, answer.stock())));
        }
        return List.copyOf(queue);
    }

    private static int readsOf(String offerId, Integer reads) {
        int stated = reads == null ? 1 : reads;
        if (stated < 1) {
            throw new IllegalArgumentException(
                    "basket.offer-fixture of " + offerId + " states " + reads + " reads, which is no answer");
        }
        return stated;
    }

    private static OfferObservation.Stock stockOf(String offerId, String stock) {
        String answer = stated(stock, offerId, "answers[].stock").trim();
        if (answer.equalsIgnoreCase(OfferObservation.Stock.NotRead.notRead.name())) {
            return OfferObservation.Stock.NotRead.notRead;
        }
        try {
            return new OfferObservation.Stock.Quantity(Integer.parseInt(answer));
        } catch (NumberFormatException notACount) {
            throw new IllegalArgumentException("basket.offer-fixture of " + offerId + " states stock '" + stock
                    + "', which is neither notRead nor a count of units", notACount);
        }
    }

    private static FixtureOfferCatalog.Failure faultOf(String offerId, String fault) {
        if (fault == null || fault.isBlank()) {
            return FixtureOfferCatalog.Failure.none;
        }
        String stated = fault.trim();
        if (stated.equalsIgnoreCase("unreadable")) {
            return FixtureOfferCatalog.Failure.serverError;
        }
        if (stated.equalsIgnoreCase(FixtureOfferCatalog.Failure.none.name())) {
            return FixtureOfferCatalog.Failure.none;
        }
        throw new IllegalArgumentException("basket.offer-fixture of " + offerId + " states fault '" + fault
                + "', which is neither unreadable nor none");
    }

    private static int faultAfterOf(String offerId, Integer faultAfter,
            FixtureOfferCatalog.Failure fault) {
        int stated = faultAfter == null ? 0 : faultAfter;
        if (stated < 0) {
            throw new IllegalArgumentException("basket.offer-fixture of " + offerId + " states fault-after "
                    + faultAfter + ", which is no read count");
        }
        if (stated > 0 && fault == FixtureOfferCatalog.Failure.none) {
            throw new IllegalArgumentException("basket.offer-fixture of " + offerId
                    + " states fault-after " + faultAfter + " without a fault");
        }
        return stated;
    }

    private static String stated(String value, String offerId, String key) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("basket.offer-fixture" + (offerId == null ? "" : " of " + offerId)
                    + " states no " + key);
        }
        return value;
    }

    private static long stated(Long value, String offerId, String key) {
        if (value == null) {
            throw new IllegalArgumentException("basket.offer-fixture of " + offerId + " states no " + key);
        }
        return value;
    }

    @ConfigurationProperties("browsing.estimate")
    record ProbeSettings(boolean confirmAtProbe) {
    }

    @ConfigurationProperties(prefix = "basket")
    record Settings(String currency) {
    }
}
