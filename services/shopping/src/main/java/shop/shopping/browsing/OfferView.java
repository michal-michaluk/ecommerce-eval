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

/**
 * Element 03's page as element 12 answers it: element 04's object and element 06's sentence in one body, so the page paints from
 * one request and the date is never a second call (element 12 RULE-1).
 *
 * <p><strong>The document is element 04's, section by section, and nothing else.</strong> {@code identity}, {@code variants},
 * {@code price}, {@code availability} and {@code seller} are carried as the model states them — an unstated optional field
 * travels as {@code null}, the value element 04's own field table names for {@code price.prior}, {@code seller.name} and
 * {@code seller.recommends} (a {@code null} name renders {@code unstated}), never as an invented zero or an empty string — and
 * the three words the wire spells differently from
 * the model are translated here: {@code condition} is {@code new | used | refurbished}, {@code account_type} is
 * {@code company | private}, and an amount is the {@code pl-PL} text element 04's field table states ({@code "85,67"}), which is
 * {@link Money#toMinor()} printed with the currency's two decimals and no symbol beside it.
 *
 * <p><strong>Two must-nots travel as must-nots.</strong> The warehouse's stock count is not a component of this view (D9 keeps
 * {@code z N sztuk} off the page), and {@code media}, {@code parameters}, {@code ratings}, {@code other_sellers} and
 * {@code returns} are absent: no golden of element 09 states a value of any of them, so their wire shape would be invented here.
 *
 * <p><strong>The sentence is composed, never re-derived.</strong> The warehouse comes from the offer's {@code fulfilment}, the lane
 * from the configuration's {@code default_lane} and the destination zone from its {@code default_delivery_zone} (element 07 §Inputs)
 * — one shipment of one line (D22) — and the date is {@link DeliveryEstimate}'s. The cut-off printed beside it is the row for
 * {@code warehouse × carrier × service}, looked up here because element 06 renders the lane's cut-off and the calculation keeps its
 * own lookup private; the price is {@link DeliveryRates#rateFor} on the channel the price badge states; and
 * {@link QuotedEtaRender} turns the three into the sentence, including the {@code SMART} label a free rate is attributable to.
 * An offer with no warehouse, and a page whose country has no configuration to walk, answer the absent line with
 * {@code NO_LEG_DATA} (element 04's own field table, element 07 RULE-6) rather than an HTTP error (element 12 RULE-2).
 *
 * @param identity     the offer's number, title, brand, condition and breadcrumb
 * @param variants     the dimensions and the provider's selection
 * @param price        the current amount as text, a prior one only when it is a reduction, and the badge; absent when unpriced
 * @param availability whether the hand-off is offered
 * @param seller       who sells it; absent when the provider names none
 * @param eta          the delivery sentence, or the named reason there is none
 */
record OfferView(
        IdentityView identity,
        VariantsView variants,
        PriceView price,
        ItemAvailability availability,
        SellerView seller,
        EtaView eta) {

    /** D50: one currency on every page of this increment, and the one the delivery rate is charged in. */
    private static final String CURRENCY = "PLN";

    /** The badge that names the channel delivery is free on (element 04 §Variants, element 06 RULE-4). */
    private static final String SMART = "SMART";

    private static final int CENTS = 100;

    /**
     * The page of one offer.
     *
     * @param content       the offer as element 04 states it
     * @param configuration the configuration the date is walked with, absent when the country has none
     * @param probe         the confirmation instant the page quotes with (element 12 RULE-4)
     * @param confirmAt     the request's {@code confirm_at}, absent when it names none
     * @param rates         what delivery costs, as the deployment states it
     * @return the page element 03 renders
     */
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

    /** The rate one shipment is charged, on the channel the price badge states. */
    private static Money chargedOf(OfferContent content, DeliveryRates rates) {
        return rates.rateFor(channelOf(content), CURRENCY);
    }

    private static Channel channelOf(OfferContent content) {
        return content.price() != null && SMART.equals(content.price().badge()) ? Channel.smart : Channel.standard;
    }

    /** Element 06 prints the lane's cut-off; element 07 reads the same row privately to decide the dispatch day. */
    private static LocalTime cutoffOf(DeliveryTimeConfiguration configuration, Shipment shipment) {
        return configuration.cutoffs().stream()
                .filter(cutoff -> cutoff.warehouse().equals(shipment.warehouse()))
                .filter(cutoff -> cutoff.carrier().equals(shipment.carrier()))
                .filter(cutoff -> cutoff.service().equals(shipment.service()))
                .findFirst()
                .map(Cutoff::time)
                .orElse(null);
    }

    /**
     * The offer's identity as the page carries it: the number the route is read by, the title the page is nothing without, the
     * brand, the condition in element 04's three words and the breadcrumb path.
     *
     * @param offerNumber the offer's number
     * @param title       the product title
     * @param brand       the brand and whether it is verified; absent when the provider names none
     * @param condition   {@code new}, {@code used} or {@code refurbished}; absent when none is stated
     * @param breadcrumb  the category path, empty when the provider states none
     */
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

    /**
     * The brand as the capture shows it.
     *
     * @param name     the brand's name, absent when none is stated
     * @param verified whether the brand is verified — {@code false} means not verified, never unknown (element 04)
     */
    record BrandView(String name, Boolean verified) {

        static BrandView ofNullable(OfferBrand brand) {
            return brand == null ? null : new BrandView(brand.name(), brand.verified());
        }
    }

    /**
     * The variant block: the dimension names, the provider's current selection and how many variants the offer carries.
     *
     * @param attributes the dimension names, empty for a single-variant offer
     * @param selected   the selected {@code "<dimension>#<value>"} per dimension, empty for a single-variant offer
     * @param offered    how many variants the offer carries, absent when the provider states none
     */
    record VariantsView(List<String> attributes, List<String> selected, Integer offered) {

        static VariantsView of(OfferVariants variants) {
            return new VariantsView(variants.attributes(), variants.selected(), variants.offered());
        }
    }

    /**
     * What the price panel shows: the amount one unit is sold at, a prior amount only when it is a reduction (element 04 RULE-3 is
     * already decided by {@link OfferPrice}) and the badge beside it.
     *
     * @param current the current amount as {@code pl-PL} text ({@code "85,67"}), absent when the offer carries no price
     * @param prior   the prior amount as the same text, absent when it is no reduction
     * @param badge   the provider's badge ({@code SMART}), absent when it states none
     */
    record PriceView(String current, String prior, String badge) {

        static PriceView ofNullable(OfferPrice price) {
            return price == null ? null : new PriceView(textOf(price.current()), textOf(price.prior()), price.badge());
        }

        /** Element 04 states an amount as PLN with two decimals: {@code 85,67}, never {@code 85670} and never {@code 85,67 zł}. */
        private static String textOf(Money amount) {
            if (amount == null) {
                return null;
            }
            long minor = amount.toMinor();
            return "%d,%02d".formatted(minor / CENTS, minor % CENTS);
        }
    }

    /**
     * Who sells the offer.
     *
     * @param name        the seller's name, absent when the provider names none — the page renders {@code unstated}
     * @param accountType {@code company} or {@code private}, absent when none is stated
     * @param recommends  the recommendation as the provider writes it ({@code "99,5"}), absent when none is stated
     */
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
