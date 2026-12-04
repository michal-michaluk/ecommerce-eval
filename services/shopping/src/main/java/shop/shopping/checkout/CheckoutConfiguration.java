package shop.shopping.checkout;

import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import shop.shopping.delivery.DeliveryMethod;
import shop.shopping.delivery.DeliveryMethodKind;
import shop.shopping.money.Money;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(CheckoutConfiguration.DeliveryMethodProperties.class)
class CheckoutConfiguration {

    private static final String CURRENCY = "PLN";

    @Bean
    DeliveryMethods deliveryMethods(DeliveryMethodProperties properties) {
        return new ConfiguredDeliveryMethods(catalogueOf(properties));
    }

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

    private static Money money(Long amount, String key, String code) {
        if (amount == null) {
            throw new IllegalArgumentException("checkout.delivery" + named(code) + " states no " + key);
        }
        return new Money(amount, CURRENCY);
    }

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

    @ConfigurationProperties("checkout.delivery")
    record DeliveryMethodProperties(List<Method> methods) {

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

        record Eligibility(List<String> content) {
        }
    }
}
