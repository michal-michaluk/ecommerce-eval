package shop.shopping.basket;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import shop.shopping.money.Money;
import shop.shopping.offer.OfferFulfilment;
import shop.shopping.offer.OfferObservation;
import shop.shopping.offer.OfferRecord;

final class FixtureOfferCatalog implements OfferCatalog {

    static final String SELLER = "FIXTURE_SELLER";

    static final OfferFulfilment SHIPS_FROM = new OfferFulfilment("WAW-1", false);

    static final int LEDGER_CAPACITY = 32;
    private static final String CURRENCY = "PLN";
    private static final long LIST_PRICE = 109890;
    private static final long CURRENT_PRICE = 99890;
    private static final long DISCOUNT = 10000;

    private final Clock clock;
    private final Map<String, Seeded> offers = new LinkedHashMap<>();
    private final Deque<List<String>> reads = new ArrayDeque<>(LEDGER_CAPACITY);
    private Failure failure = Failure.none;

    FixtureOfferCatalog(Clock clock) {
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    FixtureOfferCatalog(Clock clock, List<Offering> offerings) {
        this(clock);
        offerings.forEach(this::seed);
    }

    @Override
    public List<OfferRecord> read(List<String> offerIds) {
        Objects.requireNonNull(offerIds, "offerIds");
        if (offerIds.isEmpty()) {
            offers.values().forEach(Seeded::rewind);
            return List.of();
        }
        remember(offerIds);
        return switch (failureOf(offerIds)) {
            case malformedRequest -> List.of();
            case unauthorized, forbidden, timeout, serverError -> offerIds.stream().map(this::unreadable).toList();
            case none -> offerIds.stream().map(this::answered).toList();
        };
    }

    void sells(String offerId, int units) {
        offers.put(offerId, new Seeded(aDescription(offerId), SHIPS_FROM, OfferObservation.OfferState.onSale,
                List.of(new OfferObservation.Stock.Quantity(units)), Failure.none, 0));
    }

    void sellsFrom(String offerId, OfferFulfilment shipsFrom, int units) {
        offers.put(offerId, new Seeded(aDescription(offerId), shipsFrom, OfferObservation.OfferState.onSale,
                List.of(new OfferObservation.Stock.Quantity(units)), Failure.none, 0));
    }

    void sellsNamingNoWarehouse(String offerId, int units) {
        sellsFrom(offerId, null, units);
    }

    void sellsWithoutStockRead(String offerId) {
        offers.put(offerId, new Seeded(aDescription(offerId), SHIPS_FROM, OfferObservation.OfferState.onSale,
                List.of(OfferObservation.Stock.NotRead.notRead), Failure.none, 0));
    }

    void removed(String offerId) {
        offers.put(offerId, new Seeded(null, SHIPS_FROM, OfferObservation.OfferState.removed,
                List.of(OfferObservation.Stock.NotRead.notRead), Failure.none, 0));
    }

    @Override
    public Optional<OfferFulfilment> fulfilmentOf(String offerId) {
        return Optional.ofNullable(offers.get(offerId)).map(Seeded::fulfilment).filter(Objects::nonNull);
    }

    void failingWith(Failure fault) {
        this.failure = Objects.requireNonNull(fault, "fault");
    }

    private Failure failureOf(List<String> offerIds) {
        if (failure != Failure.none) {
            return failure;
        }
        return offerIds.stream()
                .map(offers::get)
                .filter(Objects::nonNull)
                .map(Seeded::faultNow)
                .filter(seededFault -> seededFault != Failure.none)
                .findFirst()
                .orElse(Failure.none);
    }

    List<List<String>> reads() {
        return List.copyOf(reads);
    }

    private void remember(List<String> offerIds) {
        if (reads.size() == LEDGER_CAPACITY) {
            reads.removeFirst();
        }
        reads.addLast(List.copyOf(offerIds));
    }

    private void seed(Offering offering) {
        Seeded seeded = new Seeded(offering.description(), offering.fulfilment(), offering.offerState(),
                offering.stockAnswers(), offering.fault(), offering.faultAfter());
        if (offers.put(offering.offerId(), seeded) != null) {
            throw new IllegalArgumentException("the fixture seeds one offer twice, got " + offering.offerId());
        }
    }

    private OfferRecord answered(String offerId) {
        Seeded seeded = offers.get(offerId);
        return seeded == null
                ? recordOf(offerId, null, OfferObservation.OfferState.removed)
                : seeded.asRecord(offerId, Instant.now(clock));
    }

    private OfferRecord unreadable(String offerId) {
        return recordOf(offerId, null, OfferObservation.OfferState.notRead);
    }

    private OfferRecord recordOf(String offerId, OfferRecord.OfferDescription description,
            OfferObservation.OfferState offerState) {
        return new OfferRecord(offerId, description, offerState, OfferObservation.Stock.NotRead.notRead,
                Instant.now(clock));
    }

    private static OfferRecord.OfferDescription aDescription(String offerId) {
        return new OfferRecord.OfferDescription(SELLER, "Fixture offer " + offerId, "fixture-" + offerId,
                new Money(LIST_PRICE, CURRENCY), new Money(CURRENT_PRICE, CURRENCY),
                new Money(DISCOUNT, CURRENCY, Money.Kind.discount));
    }

    record Offering(String offerId, OfferRecord.OfferDescription description, OfferFulfilment fulfilment,
            OfferObservation.OfferState offerState, List<OfferObservation.Stock> stockAnswers, Failure fault,
            int faultAfter) {

        Offering {
            Objects.requireNonNull(offerId, "offerId");
            Objects.requireNonNull(offerState, "offerState");
            Objects.requireNonNull(fault, "fault");
            if (faultAfter < 0) {
                throw new IllegalArgumentException("an offer cannot fault before its first read, got " + faultAfter);
            }
            if (stockAnswers == null || stockAnswers.isEmpty()) {
                throw new IllegalArgumentException("an offer answers at least one read, got none for " + offerId);
            }
        }
    }

    private static final class Seeded {

        private final OfferRecord.OfferDescription description;
        private final OfferFulfilment fulfilment;
        private final OfferObservation.OfferState offerState;
        private final List<OfferObservation.Stock> stockAnswers;
        private final Failure fault;
        private final int faultAfter;
        private int read;
        private int answered;

        private Seeded(OfferRecord.OfferDescription description, OfferFulfilment fulfilment,
                OfferObservation.OfferState offerState, List<OfferObservation.Stock> stockAnswers, Failure fault,
                int faultAfter) {
            this.description = description;
            this.fulfilment = fulfilment;
            this.offerState = offerState;
            this.stockAnswers = List.copyOf(stockAnswers);
            this.fault = fault;
            this.faultAfter = faultAfter;
        }

        private OfferFulfilment fulfilment() {
            return fulfilment;
        }

        private Failure faultNow() {
            return answered < faultAfter ? Failure.none : fault;
        }

        private OfferRecord asRecord(String offerId, Instant readAt) {
            return new OfferRecord(offerId, description, offerState, next(), readAt);
        }

        private OfferObservation.Stock next() {
            OfferObservation.Stock stock = stockAnswers.get(Math.min(read, stockAnswers.size() - 1));
            read = Math.min(read + 1, stockAnswers.size());
            answered++;
            return stock;
        }

        private void rewind() {
            read = 0;
            answered = 0;
        }
    }

    enum Failure {
        none,
        unauthorized,
        forbidden,
        timeout,
        serverError,
        malformedRequest
    }
}
