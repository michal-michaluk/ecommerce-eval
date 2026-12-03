package shop.shopping.checkout;

import java.time.Clock;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Element 14's wiring, in the shape {@link PaymentConfirmationConfiguration} and {@link CheckoutConfiguration} already have: the
 * deployment's {@code checkout.catalogue.*} block binds into a {@code @ConfigurationProperties} record and the port is built from
 * it here, so no model type of this slice carries a framework annotation (D3, D46).
 *
 * <p>What it decides is only which answer the fixture gives: the fault arrives from configuration, never from a runtime fault
 * endpoint (D46), and the instant of every read comes from the one {@link Clock} bean, because the slice keeps no clock of its
 * own. The fault has no default in code: an absent one is a configuration defect refused while the bean is created, so a pod
 * whose block is lost cannot silently answer as though the catalogue were healthy.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(OfferSnapshotReadConfiguration.CatalogueProperties.class)
class OfferSnapshotReadConfiguration {

    /**
     * The one adapter behind element 14's port.
     *
     * @param properties the {@code checkout.catalogue.*} block
     * @param clock      the slice's clock, the instant every answer is stamped with
     * @return the read every re-pricing asks once
     */
    @Bean
    OfferSnapshotRead offerSnapshotRead(CatalogueProperties properties, Clock clock) {
        return new FixtureOfferSnapshotRead(clock, properties.fault());
    }

    /**
     * The {@code checkout.catalogue.*} block of {@code application.yml} as it binds — the fault and nothing else, because the
     * seeds and the amounts are the fixture's own until a catalogue adapter replaces it.
     *
     * @param fault {@code none}, {@code price-changed} or {@code unavailable} (D46)
     */
    @ConfigurationProperties("checkout.catalogue")
    record CatalogueProperties(String fault) {
    }
}
