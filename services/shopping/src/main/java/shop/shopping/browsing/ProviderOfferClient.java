package shop.shopping.browsing;

import java.util.List;
import java.util.Optional;

import com.fasterxml.jackson.annotation.JsonProperty;
import org.springframework.stereotype.Component;

import shop.shopping.offer.OfferUnreadable;
import shop.shopping.offer.OfferUnreadable.Reason;
import shop.shopping.money.Money;
import shop.shopping.offer.ItemAvailability;
import shop.shopping.offer.OfferBrand;
import shop.shopping.offer.OfferContent;
import shop.shopping.offer.OfferContentRead;
import shop.shopping.offer.OfferFulfilment;
import shop.shopping.offer.OfferIdentity;
import shop.shopping.offer.OfferPrice;
import shop.shopping.offer.OfferSeller;
import shop.shopping.offer.OfferStock;
import shop.shopping.offer.OfferVariants;

@Component
final class ProviderOfferClient implements OfferContentRead {

    private static final String OFFERS = "/offers/";

    private static final String OFFER_NOT_FOUND = "OFFER_NOT_FOUND";

    private static final String NEW = "new";

    private static final String USED = "used";

    private static final String REFURBISHED = "refurbished";

    private static final String COMPANY = "company";

    private static final String PRIVATE = "private";

    static final String MOVED_PRICE = "101,89";

    private final ProviderHttpClient provider;

    private final ProviderFault fault;

    ProviderOfferClient(ProviderHttpClient provider, BrowsingConfiguration.ProviderProperties settings) {
        this.provider = provider;
        this.fault = settings.fault();
    }

    @Override
    public Optional<OfferContent> read(String offerNumber) {
        if (offerNumber == null || offerNumber.isBlank()) {
            throw new IllegalArgumentException("a read names no offer, got " + offerNumber);
        }
        String route = OFFERS + ProviderHttpClient.encoded(offerNumber);
        try {
            return provider.answered(route, OFFER_NOT_FOUND)
                    .map(body -> contentOf(provider.mapped(body, Answer.class)));
        } catch (ProviderUnreadable unreadable) {
            throw new OfferUnreadable(reasonOf(unreadable.reason()), unreadable.getMessage(), unreadable);
        }
    }

    private static Reason reasonOf(ProviderUnreadable.Reason reason) {
        return switch (reason) {
            case refused -> Reason.refused;
            case unanswered -> Reason.unanswered;
        };
    }

    private OfferContent contentOf(Answer answer) {
        return new OfferContent(identityOf(answer.identity()), variantsOf(answer.variants()), priceOf(answer.price()),
                availabilityOf(answer.availability()), stockOf(answer.stock()), sellerOf(answer.seller()),
                fulfilmentOf(answer.fulfilment()), List.of(), List.of(), null, null, null, null, null);
    }

    private static OfferIdentity identityOf(Identity stated) {
        if (stated == null) {
            throw new OfferUnreadable(Reason.refused, "the offer answer states no identity");
        }
        return new OfferIdentity(stated.offerNumber(), stated.productNumber(), stated.title(), brandOf(stated.brand()),
                conditionOf(stated.condition()), stated.breadcrumb());
    }

    private static OfferBrand brandOf(Brand stated) {
        return stated == null ? null : new OfferBrand(stated.name(), stated.verified());
    }

    private static OfferIdentity.Condition conditionOf(String stated) {
        return switch (stated == null ? "" : stated) {
            case "" -> null;
            case NEW -> OfferIdentity.Condition.newCondition;
            case USED -> OfferIdentity.Condition.usedCondition;
            case REFURBISHED -> OfferIdentity.Condition.refurbishedCondition;
            default -> throw new OfferUnreadable(Reason.refused, "the provider states the condition " + stated
                    + ", which is none of new, used, refurbished");
        };
    }

    private static OfferVariants variantsOf(Variants stated) {
        return stated == null ? OfferVariants.singleVariant()
                : new OfferVariants(stated.attributes(), stated.selected(), stated.offered());
    }

    private OfferPrice priceOf(Price stated) {
        if (stated == null) {
            return null;
        }
        Money current = stated.current() == null ? null : ProviderHttpClient.amountOf(currentTextOf(stated.current()));
        return new OfferPrice(current, priorOf(current, stated.prior()), stated.badge());
    }

    private String currentTextOf(String stated) {
        return fault == ProviderFault.priceChanged ? MOVED_PRICE : stated;
    }

    private static Money priorOf(Money current, String prior) {
        if (current == null || prior == null) {
            return null;
        }
        Money stated = ProviderHttpClient.amountOf(prior);
        return stated.amount() > current.amount() ? stated : null;
    }

    private static ItemAvailability availabilityOf(ItemAvailability stated) {
        return OfferUnreadable.required(stated, "availability");
    }

    private static OfferStock stockOf(Stock stated) {
        if (stated == null) {
            return null;
        }
        return new OfferStock(OfferUnreadable.required(stated.units(), "stock units"));
    }

    private static OfferSeller sellerOf(Seller stated) {
        return stated == null ? null
                : new OfferSeller(stated.name(), accountTypeOf(stated.accountType()), stated.recommends());
    }

    private static OfferSeller.AccountType accountTypeOf(String stated) {
        return switch (stated == null ? "" : stated) {
            case "" -> null;
            case COMPANY -> OfferSeller.AccountType.company;
            case PRIVATE -> OfferSeller.AccountType.privateSeller;
            default -> throw new OfferUnreadable(Reason.refused, "the provider states the seller account type " + stated
                    + ", which is neither company nor private");
        };
    }

    private static OfferFulfilment fulfilmentOf(Fulfilment stated) {
        return stated == null ? null
                : new OfferFulfilment(stated.warehouse(), stated.customOrder() != null && stated.customOrder());
    }

    private record Answer(Identity identity, Variants variants, Price price, ItemAvailability availability,
            Stock stock, Seller seller, Fulfilment fulfilment) {
    }

    private record Identity(@JsonProperty("offer_number") String offerNumber,
            @JsonProperty("product_number") String productNumber, String title, Brand brand, String condition,
            List<String> breadcrumb) {
    }

    private record Brand(String name, Boolean verified) {
    }

    private record Variants(List<String> attributes, List<String> selected, Integer offered) {
    }

    private record Price(String current, String prior, String badge) {
    }

    private record Stock(Integer units) {
    }

    private record Seller(String name, @JsonProperty("account_type") String accountType, String recommends) {
    }

    private record Fulfilment(String warehouse, @JsonProperty("custom_order") Boolean customOrder) {
    }
}
