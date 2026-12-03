package shop.shopping.delivery;

import java.util.Optional;

/**
 * The one way this context reads the estimate's configuration — the port element 07's calculation and the basket both reach
 * {@link DeliveryTimeConfiguration} through, written in the consumer's language so the provider behind it can be replaced.
 *
 * <p><strong>An unconfigured country is an empty answer, never an invented configuration.</strong> The provider refuses a country
 * it holds no configuration for with a named {@code 404 NO_CONFIGURATION} (element 09 step 5); the adapter surfaces that refusal as
 * an empty {@link Optional} and the caller turns it into its own named answer — the page's {@code NO_CONFIGURATION} or the basket's
 * absence of a date. Absence is expressed once, here, so no caller has to tell an empty configuration from a missing one, and an
 * adapter needs no HTTP type in this package to say either.
 *
 * <p>One answer reads one document: a caller that holds two reads, from before and after a change, joins them through
 * {@link DeliveryTimeConfiguration#agreedVersion(java.util.List)} before it uses either, which is where element 08 RULE-5 stops a
 * retired number from entering a date.
 *
 * <p>There is no default country, no fallback zone and no cache: a configuration is read when it is needed, and what comes back is
 * exactly what the provider stated (element 08 — the current state is authoritative, D23).
 */
public interface DeliveryTimeConfigurationRead {

    /**
     * Reads the configuration of one country.
     *
     * @param country the country the configuration answers for, never blank
     * @return the configuration as the provider states it, or empty when no configuration is held for that country
     */
    Optional<DeliveryTimeConfiguration> read(String country);
}
