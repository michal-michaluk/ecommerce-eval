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

/**
 * The basket's own configuration, in one place and one style for the {@code basket} prefix.
 *
 * <p>The currency an empty basket is opened in. Nothing in the specification says what a basket with no item is priced in,
 * while the API reports a currency on exactly that basket (element 07, {@code basket} step 2), so the deployment states it —
 * {@code SHOPPING_BASKET_CURRENCY} in the cluster, {@code basket.currency} in a profile — and {@link #currencyCode(String)}
 * refuses a code ISO-4217 does not know, so a misconfigured deployment fails while its bean is created instead of on the first
 * basket.
 *
 * <p><strong>The estimate reads no block of its own.</strong> {@code basket.estimate.*} and its 2–4 day range retired with the
 * configured range they stated (element 13 change 2/4): the date is element 07's calculation, its numbers are the provider's
 * {@code delivery-time-configuration}, and the only switch left is the {@code confirm_at} probe every date golden needs (D26).
 *
 * <p><strong>One rate table for the whole service.</strong> {@code basket.delivery.*} is bound once, in
 * {@code BrowsingConfiguration}, and this class consumes the {@link DeliveryRates} bean it publishes: the basket and the page quote
 * the same amount, and a second binder could only make them disagree.
 *
 * <p>The three pure policies are beans here and nowhere else: element 04's calculation, element 07's estimate through its
 * configuration port, and the probe both read configuration and a caller's instant and hold no state — and without the beans neither
 * a render nor the handover could price or date anything.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties({BasketConfiguration.Settings.class, BasketConfiguration.OfferFixture.class,
        BasketConfiguration.ProbeSettings.class})
class BasketConfiguration {

    /**
     * The currency a basket is opened in, as the configuration states it — a {@code String} of one ISO-4217 code, because that
     * is what {@link Money} carries and what the aggregate stores.
     *
     * @param settings the {@code basket.*} block
     * @return the code every basket this deployment opens is priced in
     */
    @Bean
    String basketCurrency(Settings settings) {
        return currencyCode(settings.currency());
    }

    /**
     * The one currency a basket holds, normalised once: ISO-4217 codes are case-insensitive, so {@code pln} and {@code PLN}
     * name the same currency, and a basket opened in {@code "pln"} would refuse every {@code PLN} amount it was offered. The
     * normalised code is what {@link Money#zero(String)} accepts and what the basket stores.
     *
     * @param code the ISO-4217 code a new basket is opened in, in its canonical upper-case form
     * @return the normalised code, refused when ISO-4217 gives it no decimal scale
     */
    static String currencyCode(String code) {
        String requested = Objects.requireNonNull(code, "code").trim().toUpperCase(Locale.ROOT);
        return Money.zero(requested).currency();
    }

    /**
     * Element 08's port as this increment has it (D38): the fixture adapter stands in for a provider that publishes no
     * shop-facing offer read yet, and the browsing slice's adapter replaces it without this wiring changing.
     *
     * <p>It is a bean because the render route is the port's first caller (D60): without it neither the pull on read nor an add
     * could answer anything, and the service would not start with a dependency nobody provides.
     *
     * <p>The seed is the deployment's (D67): {@code basket.offer-fixture.offers} is what the cluster states, so a fixture with
     * no key is an empty catalog — the shape every test and every deployment that states no seed keeps — and a stated one is
     * converted here, at bean creation, so a malformed seed fails the pod instead of answering a wrong row on step 3.
     *
     * @param clock   the clock the adapter stamps its reads with
     * @param fixture the {@code basket.offer-fixture.*} block, absent when the deployment seeds nothing
     * @return the catalog the basket reads its offers through
     */
    @Bean
    OfferCatalog offerCatalog(Clock clock, OfferFixture fixture) {
        return new FixtureOfferCatalog(clock, offeringsOf(fixture));
    }

    /**
     * Element 04's calculation, charging the delivery the deployment states.
     *
     * <p>The rate table is the service's one bean ({@code BrowsingConfiguration}), so a page and a basket cannot quote two prices
     * for one delivery; an absent {@code basket.delivery} block, or one that states only half of it, was already answered key by key
     * with the capture's {@code 9,99 zł} a shipment and free on SMART (element 04 §Parameters).
     *
     * @param rates what one seller shipment costs on the given channel
     * @return the calculation the view and the handover price with
     */
    @Bean
    BasketPriceCalculation basketPriceCalculation(DeliveryRates rates) {
        return new BasketPriceCalculation(rates);
    }

    /**
     * Element 12 RULE-4's probe switch, as the deployment states it — the key the offer route reads too, so one deployment states
     * once whether a caller may name the instant both routes quote with.
     *
     * @param clock    the service's one clock, read when the probe is not honoured
     * @param settings the {@code browsing.estimate.*} block
     * @return the confirmation instant every basket estimate is computed from
     */
    @Bean
    ConfirmAt confirmAt(Clock clock, ProbeSettings settings) {
        return new ConfirmAt(clock, settings.confirmAtProbe());
    }

    /**
     * Element 07's estimate as the basket holds it: the calculation through its configuration port, the offers' own warehouses and
     * the confirmation instant.
     *
     * <p>It is a bean for the reason the two calculations are: it holds no state, and a service that built it per render would read
     * the deployment's switch in a second place.
     *
     * @param configurations the provider's {@code delivery-time-configuration}, the calculation's only source of numbers
     * @param offers         the catalog the pull already read, which also answers where an offer ships from
     * @param confirmAt      the instant the answers are computed from
     * @return the per-shipment estimate the view and the handover read
     */
    @Bean
    ShipmentEstimates shipmentEstimates(DeliveryTimeConfigurationRead configurations, OfferCatalog offers,
            ConfirmAt confirmAt) {
        return new ShipmentEstimates(configurations, offers, confirmAt);
    }

    /**
     * The offers the deployment seeds into element 08's fixture adapter (D67), read as configuration and never compiled in:
     * the contract's offers are the browsing slice's data, and this increment states them beside the currency and the delivery
     * rate it states the same way.
     *
     * <p>One entry per offer, every field a read answers. {@code answers} is the warehouse's answer per read of that offer,
     * in order, the last one repeating — the queue is per offer because the contract turns one row out of stock while its
     * neighbours stay on sale. A seed without {@code answers} is an offer whose stock nobody read (A5). {@code fault} is the
     * provider refusing the call for this offer, the stand-in for an outage (element 06 A4, DoD18).
     *
     * @param offers the seeded offers, absent when the deployment seeds none
     */
    @ConfigurationProperties(prefix = "basket.offer-fixture")
    record OfferFixture(List<SeededOffer> offers) {

        /**
         * One seeded offer, as the deployment states it.
         *
         * @param id           the offer the provider knows, the identity every read is matched on
         * @param seller       the seller the row is grouped into as a shipment (02 RULE-7)
         * @param title        the product title, one line in the row
         * @param picture      the one picture the row shows, a URL
         * @param listPrice    the catalog's list price in fine units, which no row may hold (D53)
         * @param currentPrice the price the offer is sold at, in fine units, flattened by the provider (D22)
         * @param discount     the discount the provider flattened, in fine units, {@code 0} when it names none (D22)
         * @param currency     the ISO-4217 code every amount of this offer is in
         * @param state        {@code onSale} or {@code removed}; absent reads as {@code onSale}
         * @param answers      the warehouse answers in order of this offer's reads, absent for never read
         * @param fault        {@code unreadable} when the provider refuses the call for this offer, so the row is
         *                     {@code unavailable} and {@code stale} (A4); {@code none} or absent answers normally
         * @param faultAfter   how many reads of this offer answer before {@code fault} takes hold, absent or {@code 0} for
         *                     "from the first read on"; {@code 2} lets an add store the row and greys it on the next read
         * @param warehouse    the warehouse the offer ships from, absent when the provider names none — the shipment the row belongs
         *                     to then answers {@code NO_LEG_DATA} (element 04 {@code fulfilment}, element 07 RULE-6)
         * @param customOrder  whether the offer is made to order, absent for the standard lane
         */
        record SeededOffer(String id, String seller, String title, String picture, Long listPrice,
                Long currentPrice, Long discount, String currency, OfferObservation.OfferState state,
                List<StockAnswer> answers, String fault, Integer faultAfter, String warehouse, Boolean customOrder) {
        }

        /**
         * One entry of an offer's queue: the stock this read answers and how many reads it holds for.
         *
         * @param stock {@code notRead} or a count of units, which may be {@code 0} or below and is never repaired (D56)
         * @param reads how many consecutive reads answer it, {@code 1} when absent
         */
        record StockAnswer(String stock, Integer reads) {
        }
    }

    /**
     * The seeded offers as element 08's adapter takes them, field by field, refusing a seed that cannot answer a row.
     *
     * <p>Every refusal happens at bean creation, never on the first read: the seed is deployment configuration, never a
     * client's request, so a missing title or an unknown currency must stop the pod the way a bad {@code basket.currency}
     * does — an offer that answers {@code 200} and describes nothing would surface as {@code OFFER_READ_UNAVAILABLE} on the
     * first add (element 07 §Error contract), which is the wrong complaint about the wrong file. An absent field is an
     * {@link IllegalArgumentException}; the currency is normalised and refused by {@link #currencyCode(String)}, the one place
     * that already owns that judgement.
     *
     * @param fixture the {@code basket.offer-fixture.*} block, absent when the deployment seeds nothing
     * @return one offering per seeded offer, in the order the deployment states them
     */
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

    /**
     * Where the seeded offer ships from — element 04 {@code fulfilment} as the seed states it. A seed naming no warehouse states an
     * offer whose shipment has no date to state ({@code NO_LEG_DATA}, element 07 RULE-6), which is exactly what the page answers for
     * the same offer; a blank one stops the pod, because a blank identifier names no warehouse at all ({@link OfferFulfilment}).
     *
     * @param seed one seeded offer
     * @return the fulfilment the seed states, absent when it names no warehouse
     */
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

    /**
     * The provider's answer for one seeded offer: {@code unreadable} states the fault element 06 A4 speaks of — the call is
     * refused, so every row read with this offer is {@code unavailable} and {@code stale} — and an absent value answers
     * normally. Any other value stops the pod, the way a malformed stock answer does, because a fault nothing implements would
     * otherwise read as a healthy provider and a {@code stale} row would never be observable (DoD18).
     *
     * @param offerId the offer the seed states
     * @param fault   {@code unreadable}, {@code none}, or absent
     * @return the fault the adapter answers that offer with
     */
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

    /**
     * How many reads of one seeded offer answer before its {@code fault} takes hold. Absent or {@code 0} is the provider that
     * refuses from the first read; a positive count is the provider that stops answering after that many — which is the only
     * shape element 06 A4 can be observed in over HTTP, because a row has to exist before a read can fail against it (DoD18).
     * A count without a fault names nothing and stops the pod, like the other malformed branches.
     *
     * @param offerId    the offer the seed states
     * @param faultAfter the reads the provider still answers, absent for none
     * @param fault      the fault {@code faultOf} read from the same seed
     * @return the read the fault takes hold on
     */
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

    /**
     * Element 12 RULE-4's switch as the deployment states it — the same key {@code BrowsingConfiguration} binds for the offer page.
     *
     * <p>It is read here because the two slices are closed against each other and the probe is no shared model type: the key is one,
     * its meaning is one, and a deployment that states {@code true} publishes the clock on both routes at once. It is {@code false} in
     * the shipped block, so a deployment that loses the key answers the clock rather than an instant a caller chose.
     *
     * @param confirmAtProbe whether a caller's {@code confirm_at} names the instant the estimate is computed from
     */
    @ConfigurationProperties("browsing.estimate")
    record ProbeSettings(boolean confirmAtProbe) {
    }

    /**
     * The {@code basket.*} block. It stays a plain record: the model carries no framework annotation, so the binding lives
     * on this wiring class and the values arrive already typed.
     *
     * <p>{@code basket.delivery.*} is not here: the rate table is bound once for the whole service, beside the page that quotes it
     * ({@code BrowsingConfiguration.RateProperties}), and this slice consumes the bean.
     *
     * @param currency the ISO-4217 code a new basket is opened in
     */
    @ConfigurationProperties(prefix = "basket")
    record Settings(String currency) {
    }
}
