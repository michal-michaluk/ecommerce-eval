package shop.shopping.checkout;

import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import shop.shopping.delivery.DeliveryMethod;
import shop.shopping.delivery.DeliveryMethodKind;
import shop.shopping.money.Money;

/**
 * The checkout slice's wiring, in the shape {@code BasketConfiguration} already has: the deployment's block binds into a
 * nested {@code @ConfigurationProperties} record, and the conversion into model types happens here, so no model type of this
 * slice carries a framework annotation or names a wiring type (element 04, D3, D47).
 *
 * <p>Nothing in this class decides a method, a price or a strike: the entries, their order and both their amounts arrive from
 * {@code checkout.delivery.*} as stated (RULE-2). What it does decide is what an <em>absent</em> key means, and the answer is
 * the same for every one of them — a configuration defect, refused while the bean is created, never a silently free delivery,
 * a silently hidden method or a silently invented name (RULE-7).
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(CheckoutConfiguration.DeliveryMethodProperties.class)
class CheckoutConfiguration {

    private static final String CURRENCY = "PLN";

    /**
     * Element 04's catalogue, read from configuration.
     *
     * @param properties the {@code checkout.delivery.*} block
     * @return the port every delivery read goes through
     */
    @Bean
    DeliveryMethods deliveryMethods(DeliveryMethodProperties properties) {
        return new ConfiguredDeliveryMethods(catalogueOf(properties));
    }

    /**
     * The configured entries as the catalogue's own value, field by field.
     *
     * @param properties the {@code checkout.delivery.*} block
     * @return one entry per configured method, in configured order, empty when the deployment states no block
     */
    static List<DeliveryMethod> catalogueOf(DeliveryMethodProperties properties) {
        return properties.methods() == null
                ? List.of()
                : properties.methods().stream().map(CheckoutConfiguration::asConfigured).toList();
    }

    private static DeliveryMethod asConfigured(DeliveryMethodProperties.Method entry) {
        String code = stated(entry.code(), "code", null);
        return new DeliveryMethod(code, stated(entry.name(), "name", code), kind(entry.kind(), code),
                money(entry.price(), "price", code),
                entry.listPrice() == null ? null : money(entry.listPrice(), "listPrice", code),
                switched(entry.enabled(), code), stated(entry.promise(), "promise", code),
                entry.eligibility() == null ? null : entry.eligibility().content());
    }

    private static DeliveryMethodKind kind(DeliveryMethodKind kind, String code) {
        if (kind == null) {
            throw new IllegalArgumentException("checkout.delivery" + named(code) + " states no kind");
        }
        return kind;
    }

    /**
     * One stated amount, in PLN fine units — the currency element 04's instances state per amount, and the one amount a
     * deployment may state as {@code 0} (RULE-2, RULE-8). An absent amount is a defect, never a free delivery.
     */
    private static Money money(Long amount, String key, String code) {
        if (amount == null) {
            throw new IllegalArgumentException("checkout.delivery" + named(code) + " states no " + key);
        }
        return new Money(amount, CURRENCY);
    }

    /**
     * The switch an entry states: {@code true} offers it, {@code false} hides it from the list and from its own code (RULE-7).
     * An absent switch is a defect rather than a hidden method, because a delivery the customer lost silently is the failure
     * this rule exists to prevent.
     */
    private static boolean switched(Boolean enabled, String code) {
        if (enabled == null) {
            throw new IllegalArgumentException("checkout.delivery" + named(code) + " states no enabled");
        }
        return enabled;
    }

    private static String stated(String value, String key, String code) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("checkout.delivery" + named(code) + " states no " + key);
        }
        return value;
    }

    private static String named(String code) {
        return code == null ? "" : " of " + code;
    }

    /**
     * The {@code checkout.delivery.*} block of {@code application.yml} as it binds (D3, D47) — the configured catalogue and
     * nothing else: every amount is the deployment's stated fine-unit number, no default is applied here and nothing is
     * derived (RULE-2).
     *
     * <p>An absent key stays absent, so {@link CheckoutConfiguration#catalogueOf} is the one place that decides what a missing
     * one means. The shipped block carries exactly two entries, {@code ALLEGRO_ONE_BOX} and {@code COURIER}, in that order
     * (D47).
     *
     * @param methods the configured entries in the order a client renders them, absent when the deployment states no block
     */
    @ConfigurationProperties("checkout.delivery")
    record DeliveryMethodProperties(List<Method> methods) {

        /**
         * One configured entry, as the deployment states it.
         *
         * @param code        the opaque, stable identity (RULE-1)
         * @param name        the display text of the row
         * @param kind        {@code point} or {@code address}, the only thing deciding the location part (RULE-3)
         * @param enabled     the switch; a switched-off entry is not offered and cannot be chosen (RULE-7)
         * @param price       the amount charged, in PLN fine units; {@code 0} is a configured amount, not an absence
         * @param listPrice   the amount the page strikes out, in PLN fine units, absent when the row shows no strike (D32)
         * @param promise     the configured delivery wording, shown verbatim (RULE-6)
         * @param eligibility the content facts this entry may be judged on (RULE-5, Q10)
         */
        record Method(
                String code,
                String name,
                DeliveryMethodKind kind,
                Boolean enabled,
                Long price,
                Long listPrice,
                String promise,
                Eligibility eligibility) {
        }

        /**
         * The content facts an entry declares, which element 09 may read and this catalogue only states (RULE-5).
         *
         * @param content the declared facts, empty for every shipped entry because no material carries a size, weight or
         *                category (Q10)
         */
        record Eligibility(List<String> content) {
        }
    }
}
