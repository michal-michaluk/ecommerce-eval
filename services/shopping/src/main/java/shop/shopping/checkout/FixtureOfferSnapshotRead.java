package shop.shopping.checkout;

import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import shop.shopping.offer.Availability;
import shop.shopping.money.Money;
import shop.shopping.offer.OfferSnapshot;

/**
 * Element 14 §Fixture adapter as this increment has it (D46, D53): the stand-in for a catalogue that publishes no shop-facing
 * offer read yet, and the fault injector every negative row of element 08 and element 10 C5 needs.
 *
 * <p>It is <strong>seeded by whoever constructs it</strong>, so a test states the offer set it needs and a deployment keeps the
 * shipped one: {@link #SHIPPED_SEEDS} is the basket contract's own two offers — {@code OF-1001} ({@code 75423}, {@code LEGO Star
 * Wars X-Wing}, {@code 99,89 zł}) and {@code OF-1002} ({@code 75375}, {@code LEGO Sokół Millennium}, {@code 64,99 zł}), both
 * without a discount and both orderable — which is why the fixture serves both contracts and element 11's goldens are the money
 * the basket handed over (element 14 §Fixture adapter, D11's pattern, basket D38). A {@link Seed} carries the currency and the
 * availability as well as the amounts, so the three branches element 08 must also decide are reachable without a second stub: an
 * answer in another currency (B-3), an explicit {@link Availability#removed()} snapshot, and an {@code outOfStock} one. An id
 * nobody seeded is <strong>omitted</strong> from the answer, which is how "removed" is expressed: the answer holds one snapshot
 * per offer the provider answered about, and a fabricated row for a withdrawn offer is exactly what element 08 B-4 exists to
 * prevent.
 *
 * <p>{@code checkout.catalogue.fault} decides how it answers, and the three answers are three different observations, never a
 * guess (D46): {@code none} states the seeds with the instant of the read; {@code price-changed} states {@code OF-1001} at
 * {@code 101,89 zł} — a re-read that moves the total, which is the input the {@code 422 PRICE_CHANGED} decision is made on —
 * and {@code unavailable} answers every requested id with {@link Availability#unreadable()} and no instant, stating no price at
 * all. <strong>No exception leaves the adapter for a provider outcome</strong> in any of the three: an observation answers an
 * observation (element 14 §Port, basket 08 §Failure mapping), so a failed read greys the lines and blocks the order through
 * {@code OFFER_DETAILS_MISSING}, and never fails the page. A request that names no offer — a {@code null} list, a {@code null}
 * or blank id — is a caller's defect rather than a provider's outcome, and is refused as one.
 *
 * <p>{@code readAt} is <strong>one instant per read</strong>, sampled once before any snapshot is built (D52): it is element 03's
 * {@code repricedAt} and the ordering of two observations, so the whole batch carries the same one and no two lines of one read
 * can look ordered against each other. It comes from the one {@link Clock} bean, so {@code stale: false} is about a recent
 * instant rather than the boot of the process (element 14 §Recommendations 3), and a fixed clock makes two identical reads
 * literally identical. Every amount is in the seed's own currency, which is PLN for the shipped ones: a basket holds one
 * currency and this port converts nothing (basket 03 RULE-2, D21).
 */
final class FixtureOfferSnapshotRead implements OfferSnapshotRead {

    /** The currency the basket hands over and the one the shipped seeds are stated in (basket 03 RULE-2, D21). */
    static final String CURRENCY = "PLN";

    /** What {@code price-changed} answers for {@value #MOVED_OFFER}: {@code 101,89 zł} against the seeded {@code 99,89 zł}. */
    static final long MOVED_PRICE = 101890;

    static final String MOVED_OFFER = "OF-1001";

    /** The two offers the basket contract carries and this increment ships (element 14 §Fixture adapter). */
    static final List<Seed> SHIPPED_SEEDS = List.of(
            new Seed("OF-1001", "75423", "LEGO Star Wars X-Wing", 99890, CURRENCY, Availability.available()),
            new Seed("OF-1002", "75375", "LEGO Sokół Millennium", 64990, CURRENCY, Availability.available()));

    private final Clock clock;
    private final Map<String, Seed> seeds;
    private final Fault fault;

    /**
     * The fixture a deployment states: the shipped offers and the configured fault.
     *
     * @param clock the clock every read is stamped with
     * @param fault {@code none}, {@code price-changed} or {@code unavailable} (D46)
     */
    FixtureOfferSnapshotRead(Clock clock, String fault) {
        this(clock, SHIPPED_SEEDS, fault);
    }

    /**
     * The fixture a test states: its own offers and the fault it wants to observe.
     *
     * @param clock the clock every read is stamped with
     * @param seeds the offers the catalogue knows, none of them twice
     * @param fault {@code none}, {@code price-changed} or {@code unavailable} (D46)
     */
    FixtureOfferSnapshotRead(Clock clock, List<Seed> seeds, String fault) {
        this.clock = Objects.requireNonNull(clock, "clock");
        this.seeds = byId(seeds);
        this.fault = Fault.of(fault);
    }

    @Override
    public List<OfferSnapshot> read(List<String> offerIds) {
        List<String> requested = requested(offerIds);
        Instant readAt = Instant.now(clock);
        return switch (fault) {
            case unavailable -> requested.stream().map(FixtureOfferSnapshotRead::unreadable).toList();
            case none, priceChanged -> requested.stream().map(offerId -> answered(offerId, readAt))
                    .flatMap(Optional::stream).toList();
        };
    }

    /** The snapshot of a seeded offer, the price being the seeded one unless {@code price-changed} moves it. */
    private Optional<OfferSnapshot> answered(String offerId, Instant readAt) {
        Seed seed = seeds.get(offerId);
        return seed == null ? Optional.empty() : Optional.of(seed.snapshot(priceOf(offerId, seed), readAt));
    }

    private long priceOf(String offerId, Seed seed) {
        return fault == Fault.priceChanged && MOVED_OFFER.equals(offerId) ? MOVED_PRICE : seed.currentPrice();
    }

    /** A read that failed: the identity, the availability and no price, no identifiers and no instant. */
    private static OfferSnapshot unreadable(String offerId) {
        return new OfferSnapshot(offerId, null, null, null, null, Availability.unreadable(), null);
    }

    /**
     * The requested ids, as they are asked for — a {@code null} list or a {@code null}/blank id is a request nobody made, so it
     * is refused here instead of surfacing as a {@link NullPointerException} from a lookup.
     */
    private static List<String> requested(List<String> offerIds) {
        if (offerIds == null) {
            throw new IllegalArgumentException("a read names no offerIds");
        }
        for (String offerId : offerIds) {
            if (offerId == null || offerId.isBlank()) {
                throw new IllegalArgumentException("a read names an offerId that is absent, got " + offerIds);
            }
        }
        return List.copyOf(offerIds);
    }

    private static Map<String, Seed> byId(List<Seed> seeds) {
        Map<String, Seed> seeded = new LinkedHashMap<>();
        for (Seed seed : Objects.requireNonNull(seeds, "seeds")) {
            if (seed == null) {
                throw new IllegalArgumentException("the fixture seeds an offer that is absent");
            }
            seeded.put(seed.offerId(), seed);
        }
        if (seeded.size() != seeds.size()) {
            throw new IllegalArgumentException("the fixture seeds one offer twice, got " + seeds);
        }
        return Map.copyOf(seeded);
    }

    /**
     * One offer as whoever constructs the fixture states it: what the catalogue says about it, in which currency, and whether it
     * can be sold — the three branches element 08 decides on, all of them data rather than a rule.
     *
     * @param offerId       the identity the offer is asked about by
     * @param productNumber the catalogue's product identifier, absent when the seed states none (D39)
     * @param name          the catalogue's title, absent when the seed states none
     * @param currentPrice  the amount one unit is charged now, in fine units of {@code currency}
     * @param currency      the one currency the amounts are stated in (basket 03 RULE-2, D21)
     * @param availability  whether the offer can be sold, why, and whether the answer is stale
     */
    record Seed(String offerId, String productNumber, String name, long currentPrice, String currency,
            Availability availability) {

        Seed {
            if (offerId == null || offerId.isBlank()) {
                throw new IllegalArgumentException("a seed names no offerId");
            }
            Objects.requireNonNull(currency, "currency");
            Objects.requireNonNull(availability, "availability");
        }

        private OfferSnapshot snapshot(long price, Instant readAt) {
            return new OfferSnapshot(offerId, productNumber, name, new Money(price, currency),
                    Money.zero(currency, Money.Kind.discount), availability, readAt);
        }
    }

    /** The three answers {@code checkout.catalogue.fault} may state (D46); anything else is a configuration defect. */
    private enum Fault {
        none("none"),
        priceChanged("price-changed"),
        unavailable("unavailable");

        private final String configured;

        Fault(String configured) {
            this.configured = configured;
        }

        static Fault of(String configured) {
            for (Fault fault : values()) {
                if (fault.configured.equals(configured)) {
                    return fault;
                }
            }
            throw new IllegalArgumentException("checkout.catalogue states fault " + configured
                    + ", known are none, price-changed, unavailable");
        }
    }
}
