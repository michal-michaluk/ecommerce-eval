package shop.shopping.checkout;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.mock.env.MockEnvironment;

import shop.shopping.offer.Availability;
import shop.shopping.money.Money;
import shop.shopping.offer.OfferSnapshot;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Element 14 as this increment has it: two seeded offers answered in one batched call (D31), an id nobody seeded omitted rather
 * than invented (element 08 B-4), a read that failed answered per requested id as {@code unavailable} with reason
 * {@code notRead} and no instant, never as an exception (RULE-3, basket 08 §Failure mapping), the {@code price-changed} and
 * {@code unavailable} faults driven by configuration (D46), the pair stated as one charge and one discount (element 08 B-1), and
 * a fault nobody declared refused instead of silently answered.
 */
class OfferSnapshotReadTest {

    private static final Instant NOW = Instant.parse("2026-11-26T10:00:00Z");

    private static final String X_WING = "OF-1001";
    private static final String MILLENNIUM_FALCON = "OF-1002";
    private static final String NOBODY_SEEDED = "OF-9999";
    private static final String PLN = "PLN";

    /** The shipped block itself, read from the module's main resources — never a test-resource file of the same name. */
    private static final Resource SHIPPED = new FileSystemResource("src/main/resources/application.yml");

    @Test
    void answersTheTwoSeededOffersInOneCall() {
        assertThat(OfferSnapshotReadFixture.aFixture("none").read(List.of(MILLENNIUM_FALCON, X_WING)))
                .containsExactly(OfferSnapshotReadFixture.theMillenniumFalcon(), OfferSnapshotReadFixture.theXWing());
    }

    @Test
    void asksNothingWhenNothingIsToBeRead() {
        assertThat(OfferSnapshotReadFixture.aFixture("none").read(List.of())).isEmpty();
    }

    @Test
    void statesTheChargedPriceAndTheFlattenedDiscountAsTheTwoKindsTheRepricingReplacesTheHandoverWith() {
        OfferSnapshot xWing = OfferSnapshotReadFixture.aFixture("none").read(List.of(X_WING)).getFirst();

        assertThat(xWing.currentPrice()).isEqualTo(OfferSnapshotReadFixture.theXWing().currentPrice());
        assertThat(xWing.currentPrice().kind()).isEqualTo(Money.Kind.charge);
        assertThat(xWing.discount().amount()).isZero();
        assertThat(xWing.discount().kind()).isEqualTo(Money.Kind.discount);
        assertThat(xWing.discount().currency()).isEqualTo(PLN);
    }

    @Test
    void statesASeededOfferAvailableWithTheInstantOfTheRead() {
        OfferSnapshot xWing = OfferSnapshotReadFixture.aFixture("none").read(List.of(X_WING)).getFirst();

        assertThat(xWing.availability()).isEqualTo(Availability.available());
        assertThat(xWing.readAt()).isEqualTo(NOW);
        assertThat(xWing.productNumber()).isEqualTo("75423");
        assertThat(xWing.name()).isEqualTo("LEGO Star Wars X-Wing");
    }

    @Test
    void omitsAnIdItKnowsNothingAboutInsteadOfInventingARow() {
        assertThat(OfferSnapshotReadFixture.aFixture("none").read(List.of(X_WING, NOBODY_SEEDED)))
                .extracting(OfferSnapshot::offerId)
                .containsExactly(X_WING);
    }

    @Test
    void movesTheOnlyMovedOfferWhenTheFaultSaysThePriceChanged() {
        List<OfferSnapshot> snapshots = OfferSnapshotReadFixture.aFixture("price-changed")
                .read(List.of(X_WING, MILLENNIUM_FALCON));

        assertThat(snapshots.getFirst().currentPrice().amount()).isEqualTo(FixtureOfferSnapshotRead.MOVED_PRICE);
        assertThat(snapshots.getLast()).isEqualTo(OfferSnapshotReadFixture.theMillenniumFalcon());
        assertThat(snapshots).allSatisfy(snapshot -> assertThat(snapshot.readAt()).isEqualTo(NOW));
    }

    @Test
    void answersEveryRequestedIdUnreadableWhenTheReadFails() {
        List<OfferSnapshot> snapshots = OfferSnapshotReadFixture.aFixture("unavailable")
                .read(List.of(X_WING, MILLENNIUM_FALCON, NOBODY_SEEDED));

        assertThat(snapshots).extracting(OfferSnapshot::offerId)
                .containsExactly(X_WING, MILLENNIUM_FALCON, NOBODY_SEEDED);
        assertThat(snapshots).allSatisfy(snapshot -> {
            assertThat(snapshot.availability().reason()).isEqualTo(Availability.Reason.notRead);
            assertThat(snapshot.availability().status()).isEqualTo(Availability.Status.unavailable);
            assertThat(snapshot.readAt()).isNull();
            assertThat(snapshot.currentPrice()).isNull();
            assertThat(snapshot.discount()).isNull();
            assertThat(snapshot.productNumber()).isNull();
            assertThat(snapshot.name()).isNull();
        });
    }

    @Test
    void letsNoExceptionOutOfAReadThatFailed() {
        assertThatCode(() -> OfferSnapshotReadFixture.aFixture("unavailable").read(List.of(X_WING)))
                .doesNotThrowAnyException();
    }

    @Test
    void answersTheSameObservationOnASecondIdenticalCall() {
        List<String> requested = List.of(X_WING, MILLENNIUM_FALCON);

        assertThat(OfferSnapshotReadFixture.aFixture("none").read(requested))
                .isEqualTo(OfferSnapshotReadFixture.aFixture("none").read(requested));
        assertThat(OfferSnapshotReadFixture.aFixture("unavailable").read(requested))
                .isEqualTo(OfferSnapshotReadFixture.aFixture("unavailable").read(requested));
    }

    @Test
    void statesOneInstantForTheWholeBatch() {
        List<OfferSnapshot> snapshots = OfferSnapshotReadFixture.aFixtureSteppingASecondPerRead("none")
                .read(List.of(X_WING, MILLENNIUM_FALCON, X_WING));

        assertThat(snapshots).extracting(OfferSnapshot::readAt).containsOnly(NOW);
    }

    @Test
    void answersTheOffersATestSeedsSoTheThreeAnswersElement08DecidesOnAreReachable() {
        List<OfferSnapshot> snapshots = OfferSnapshotReadFixture
                .aFixtureOf(OfferSnapshotReadFixture.theBranchesElement08DecidesOn(), "none")
                .read(List.of(OfferSnapshotReadFixture.A_FOREIGN_OFFER, OfferSnapshotReadFixture.A_WITHDRAWN_OFFER,
                        OfferSnapshotReadFixture.AN_EMPTY_OFFER));

        assertThat(snapshots).containsExactly(OfferSnapshotReadFixture.theForeignOffer(),
                OfferSnapshotReadFixture.theWithdrawnOffer(), OfferSnapshotReadFixture.theEmptyOffer());
    }

    @Test
    void refusesABlankIdentifierInsteadOfStatingItBesideAbsence() {
        assertThatThrownBy(OfferSnapshotReadFixture::aSnapshotWithABlankProductNumber)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("productNumber");
        assertThatThrownBy(OfferSnapshotReadFixture::aSnapshotWithABlankName)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("name");
    }

    @Test
    void refusesARequestThatNamesNoOffer() {
        OfferSnapshotRead fixture = OfferSnapshotReadFixture.aFixture("none");

        assertThatThrownBy(() -> fixture.read(List.of(X_WING, " ")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining(X_WING);
        assertThatThrownBy(() -> fixture.read(null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("offerIds");
    }

    @Test
    void refusesAFaultNobodyDeclared() {
        assertThatThrownBy(() -> OfferSnapshotReadFixture.aFixtureOf("timeout"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("timeout");
        assertThatThrownBy(() -> OfferSnapshotReadFixture.aFixtureOf(null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("checkout.catalogue");
    }

    @Test
    void refusesASnapshotThatStatesAPriceTheReadDidNotObtain() {
        assertThatThrownBy(OfferSnapshotReadFixture::aSnapshotWithAPriceAndNoInstant)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining(X_WING);
        assertThatThrownBy(OfferSnapshotReadFixture::aSnapshotWithADiscountOfKindCharge)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("discount");
        assertThatThrownBy(OfferSnapshotReadFixture::aSnapshotWithoutAnOfferId)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("offerId");
    }

    @Test
    void bindsTheShippedBlockWithoutRewritingIt() {
        OfferSnapshotReadConfiguration.CatalogueProperties properties = Binder
                .get(OfferSnapshotReadFixture.environmentOf(SHIPPED))
                .bind("checkout.catalogue", Bindable.of(OfferSnapshotReadConfiguration.CatalogueProperties.class))
                .get();

        assertThat(properties.fault()).isEqualTo("none");
    }

    @Test
    void wiresTheConfiguredFaultIntoThePort() {
        new ApplicationContextRunner()
                .withUserConfiguration(OfferSnapshotReadConfiguration.class)
                .withBean(Clock.class, () -> Clock.fixed(NOW, ZoneOffset.UTC))
                .withPropertyValues("checkout.catalogue.fault=unavailable")
                .run(context -> assertThat(context.getBean(OfferSnapshotRead.class).read(List.of(X_WING)).getFirst()
                        .availability()).isEqualTo(Availability.unreadable()));
    }

    /**
     * Element 14's snapshot and its fixture as tests build them, so a test reads in the vocabulary of its own row — the two
     * seeds, a snapshot stating a price nobody read, a discount of the wrong kind, an answer with no identity.
     */
    public static final class OfferSnapshotReadFixture {

        static final String A_FOREIGN_OFFER = "OF-2001";
        static final String A_WITHDRAWN_OFFER = "OF-2002";
        static final String AN_EMPTY_OFFER = "OF-2003";

        private OfferSnapshotReadFixture() {
        }

        public static OfferSnapshotRead aFixture(String fault) {
            return aFixtureOf(fault);
        }

        public static FixtureOfferSnapshotRead aFixtureOf(String fault) {
            return aFixtureOf(FixtureOfferSnapshotRead.SHIPPED_SEEDS, fault);
        }

        public static FixtureOfferSnapshotRead aFixtureOf(List<FixtureOfferSnapshotRead.Seed> seeds, String fault) {
            return new FixtureOfferSnapshotRead(Clock.fixed(NOW, ZoneOffset.UTC), seeds, fault);
        }

        public static OfferSnapshotRead aFixtureSteppingASecondPerRead(String fault) {
            return new FixtureOfferSnapshotRead(new FakeSteppingClock(NOW), fault);
        }

        public static List<FixtureOfferSnapshotRead.Seed> theBranchesElement08DecidesOn() {
            return List.of(
                    new FixtureOfferSnapshotRead.Seed(A_FOREIGN_OFFER, "75423", "LEGO Star Wars X-Wing", 25100,
                            "EUR", Availability.available()),
                    new FixtureOfferSnapshotRead.Seed(A_WITHDRAWN_OFFER, null, null, 64990, PLN,
                            Availability.removed()),
                    new FixtureOfferSnapshotRead.Seed(AN_EMPTY_OFFER, "75375", "LEGO Sokół Millennium", 64990, PLN,
                            Availability.outOfStock()));
        }

        public static OfferSnapshot theForeignOffer() {
            return new OfferSnapshot(A_FOREIGN_OFFER, "75423", "LEGO Star Wars X-Wing", new Money(25100, "EUR"),
                    Money.zero("EUR", Money.Kind.discount), Availability.available(), NOW);
        }

        public static OfferSnapshot theWithdrawnOffer() {
            return new OfferSnapshot(A_WITHDRAWN_OFFER, null, null, new Money(64990, PLN),
                    Money.zero(PLN, Money.Kind.discount), Availability.removed(), NOW);
        }

        public static OfferSnapshot theEmptyOffer() {
            return new OfferSnapshot(AN_EMPTY_OFFER, "75375", "LEGO Sokół Millennium", new Money(64990, PLN),
                    Money.zero(PLN, Money.Kind.discount), Availability.outOfStock(), NOW);
        }

        public static OfferSnapshot theXWing() {
            return new OfferSnapshot(X_WING, "75423", "LEGO Star Wars X-Wing", new Money(99890, PLN),
                    Money.zero(PLN, Money.Kind.discount), Availability.available(), NOW);
        }

        public static OfferSnapshot theMillenniumFalcon() {
            return new OfferSnapshot(MILLENNIUM_FALCON, "75375", "LEGO Sokół Millennium", new Money(64990, PLN),
                    Money.zero(PLN, Money.Kind.discount), Availability.available(), NOW);
        }

        public static OfferSnapshot aSnapshotWithAPriceAndNoInstant() {
            return new OfferSnapshot(X_WING, "75423", "LEGO Star Wars X-Wing", new Money(99890, PLN),
                    Money.zero(PLN, Money.Kind.discount), Availability.available(), null);
        }

        public static OfferSnapshot aSnapshotWithADiscountOfKindCharge() {
            return new OfferSnapshot(X_WING, "75423", "LEGO Star Wars X-Wing", new Money(99890, PLN),
                    new Money(0, PLN), Availability.available(), NOW);
        }

        public static OfferSnapshot aSnapshotWithoutAnOfferId() {
            return new OfferSnapshot(" ", "75423", "LEGO Star Wars X-Wing", new Money(99890, PLN),
                    Money.zero(PLN, Money.Kind.discount), Availability.available(), NOW);
        }

        public static OfferSnapshot aSnapshotWithABlankProductNumber() {
            return new OfferSnapshot(X_WING, " ", "LEGO Star Wars X-Wing", new Money(99890, PLN),
                    Money.zero(PLN, Money.Kind.discount), Availability.available(), NOW);
        }

        public static OfferSnapshot aSnapshotWithABlankName() {
            return new OfferSnapshot(X_WING, "75423", "", new Money(99890, PLN),
                    Money.zero(PLN, Money.Kind.discount), Availability.available(), NOW);
        }

        public static List<PropertySource<?>> sourcesOf(Resource resource) {
            try {
                return new YamlPropertySourceLoader().load("configured", resource);
            } catch (IOException unreadable) {
                throw new UncheckedIOException(unreadable);
            }
        }

        public static MockEnvironment environmentOf(Resource resource) {
            MockEnvironment environment = new MockEnvironment();
            sourcesOf(resource).forEach(source -> environment.getPropertySources().addLast(source));
            return environment;
        }

        /** A clock that moves a second per instant it is asked for, so a batch sampled twice shows two instants. */
        private static final class FakeSteppingClock extends Clock {

            private final Instant start;
            private int step;

            private FakeSteppingClock(Instant start) {
                this.start = start;
            }

            @Override
            public ZoneId getZone() {
                return ZoneOffset.UTC;
            }

            @Override
            public Clock withZone(ZoneId zone) {
                return this;
            }

            @Override
            public Instant instant() {
                return start.plusSeconds(step++);
            }
        }
    }
}
