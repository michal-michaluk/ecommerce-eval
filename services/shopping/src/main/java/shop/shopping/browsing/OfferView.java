package shop.shopping.browsing;

import java.time.LocalTime;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonProperty;

import shop.shopping.customer.Channel;
import shop.shopping.delivery.Cutoff;
import shop.shopping.delivery.DeliveryEstimate;
import shop.shopping.delivery.DeliveryRates;
import shop.shopping.delivery.DeliveryTimeConfiguration;
import shop.shopping.delivery.EstimateAnswer;
import shop.shopping.delivery.EstimateReason;
import shop.shopping.delivery.QuotedEta;
import shop.shopping.delivery.QuotedEtaRender;
import shop.shopping.delivery.Shipment;
import shop.shopping.money.Money;
import shop.shopping.offer.ItemAvailability;
import shop.shopping.offer.OfferBrand;
import shop.shopping.offer.OfferContent;
import shop.shopping.offer.OfferIdentity;
import shop.shopping.offer.OfferPrice;
import shop.shopping.offer.OfferSeller;
import shop.shopping.offer.OfferVariants;

record OfferView(
        IdentityView identity,
        VariantsView variants,
        PriceView price,
        ItemAvailability availability,
        SellerView seller,
        EtaView eta) {

    private static final String CURRENCY = "PLN";

    private static final String SMART = "SMART";

    private static final int CENTS = 100;

    static OfferView of(OfferContent content, DeliveryTimeConfiguration configuration, EstimateProbe probe,
            String confirmAt, DeliveryRates rates) {
        return new OfferView(IdentityView.of(content.identity()), VariantsView.of(content.variants()),
                PriceView.ofNullable(content.price()), content.availability(), SellerView.ofNullable(content.seller()),
                etaOf(content, configuration, probe, confirmAt, rates));
    }

    private static EtaView etaOf(OfferContent content, DeliveryTimeConfiguration configuration, EstimateProbe probe,
            String confirmAt, DeliveryRates rates) {
        if (configuration == null || content.fulfilment() == null || content.fulfilment().warehouse() == null) {
            return EtaView.absent(EstimateReason.NO_LEG_DATA);
        }
        DeliveryTimeConfiguration.DefaultLane lane = configuration.defaultLane();
        Shipment shipment = shipmentOf(content, configuration, lane, probe, confirmAt);
        EstimateAnswer answer = new DeliveryEstimate(configuration).calculate(shipment);
        QuotedEta eta = new QuotedEtaRender(rates)
                .render(answer, chargedOf(content, rates), cutoffOf(configuration, shipment), null);
        return EtaView.of(eta);
    }

    private static Shipment shipmentOf(OfferContent content, DeliveryTimeConfiguration configuration,
            DeliveryTimeConfiguration.DefaultLane lane, EstimateProbe probe, String confirmAt) {
        String offerNumber = content.identity().offerNumber();
        return new Shipment(offerNumber, probe.confirmAt(configuration.timeZone(), confirmAt),
                content.fulfilment().warehouse(), lane.carrier(), lane.service(),
                configuration.defaultDeliveryZone(), content.fulfilment().customOrder(),
                List.of(new Shipment.Item(offerNumber, content.availability())));
    }

    private static Money chargedOf(OfferContent content, DeliveryRates rates) {
        return rates.rateFor(channelOf(content), CURRENCY);
    }

    private static Channel channelOf(OfferContent content) {
        return content.price() != null && SMART.equals(content.price().badge()) ? Channel.smart : Channel.standard;
    }

    private static LocalTime cutoffOf(DeliveryTimeConfiguration configuration, Shipment shipment) {
        return configuration.cutoffs().stream()
                .filter(cutoff -> cutoff.warehouse().equals(shipment.warehouse()))
                .filter(cutoff -> cutoff.carrier().equals(shipment.carrier()))
                .filter(cutoff -> cutoff.service().equals(shipment.service()))
                .findFirst()
                .map(Cutoff::time)
                .orElse(null);
    }

    record IdentityView(
            @JsonProperty("offer_number") String offerNumber,
            String title,
            BrandView brand,
            String condition,
            List<String> breadcrumb) {

        static IdentityView of(OfferIdentity identity) {
            return new IdentityView(identity.offerNumber(), identity.title(), BrandView.ofNullable(identity.brand()),
                    conditionOf(identity.condition()), identity.breadcrumb());
        }

        private static String conditionOf(OfferIdentity.Condition condition) {
            return switch (condition) {
                case null -> null;
                case newCondition -> "new";
                case usedCondition -> "used";
                case refurbishedCondition -> "refurbished";
            };
        }
    }

    record BrandView(String name, Boolean verified) {

        static BrandView ofNullable(OfferBrand brand) {
            return brand == null ? null : new BrandView(brand.name(), brand.verified());
        }
    }

    record VariantsView(List<String> attributes, List<String> selected, Integer offered) {

        static VariantsView of(OfferVariants variants) {
            return new VariantsView(variants.attributes(), variants.selected(), variants.offered());
        }
    }

    record PriceView(String current, String prior, String badge) {

        static PriceView ofNullable(OfferPrice price) {
            return price == null ? null : new PriceView(textOf(price.current()), textOf(price.prior()), price.badge());
        }

        private static String textOf(Money amount) {
            if (amount == null) {
                return null;
            }
            long minor = amount.toMinor();
            return "%d,%02d".formatted(minor / CENTS, minor % CENTS);
        }
    }

    record SellerView(String name, @JsonProperty("account_type") String accountType, String recommends) {

        static SellerView ofNullable(OfferSeller seller) {
            return seller == null ? null
                    : new SellerView(seller.name(), accountTypeOf(seller.accountType()), seller.recommends());
        }

        private static String accountTypeOf(OfferSeller.AccountType accountType) {
            return switch (accountType) {
                case null -> null;
                case company -> "company";
                case privateSeller -> "private";
            };
        }
    }
}
