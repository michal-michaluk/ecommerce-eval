package shop.shopping;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

/**
 * The instant every contract test reads: {@code 2026-11-26T10:00:00Z} — {@code 11:00} in {@code Europe/Warsaw} on a Thursday,
 * which is the confirmation instant a test can write down.
 *
 * <p>It is the clock the service counts from, so the two things the payload otherwise takes from the wall become literals: a
 * handover's {@code createdAt} is one value, and an estimate the probe did not state is element 07's calculated date for this
 * instant — dispatch {@code 2026-11-26} (a working day, before the {@code 18:00} cut-off), one working day to
 * {@code 2026-11-27}, walked in {@code PL-2026w47}.
 *
 * <p>A golden that states {@code confirm_at} does not read this clock at all: it names the instant the calculation walks from
 * (element 12 RULE-4), which is why {@code prototypes/basket-api.prove.md} needs no date variable and no runner derivation.
 */
@TestConfiguration
public class FixedClockFixture {

    public static final Instant NOW = Instant.parse("2026-11-26T10:00:00Z");

    @Bean
    @Primary
    Clock fixedClock() {
        return Clock.fixed(NOW, ZoneOffset.UTC);
    }
}
