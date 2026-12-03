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

/**
 * {@code GET /offers/{offerNumber}} as {@link OfferContentRead} states it — element 09's first route, translated into element 04's
 * object and nothing else (element 13 change 3, RULE-1).
 *
 * <p><strong>The provider answers whole objects and this adapter assembles nothing</strong> (element 09 RULE-1): every section the
 * body carries becomes the component of one {@link OfferContent}, and every section it does not carry stays absent rather than
 * invented. Two absences are stated rules and not omissions: a body with no {@code variants} block is a single-variant offer
 * ({@link OfferVariants#singleVariant()}, RULE-2) because a page always has a selection, and a {@code prior} price that is no
 * reduction states none, because {@link OfferPrice} would refuse it and RULE-3 prints nothing for it anyway.
 *
 * <p><strong>Both availability facts travel</strong>: the state the page carries ({@link ItemAvailability}) and the warehouse's
 * count for the basket's decision ({@link OfferStock}, element 09 RULE-7, D25). The count is carried here and re-exported by no
 * view — D9 keeps it off the PDP wire.
 *
 * <p><strong>Two refusals, two answers.</strong> An offer the provider does not hold is {@code 404 OFFER_NOT_FOUND} and becomes an
 * empty {@link Optional}, which is the absence the port declares; anything the adapter cannot read — another status, another code,
 * a property element 04 does not model, a body with no identity or no availability — becomes {@link OfferUnreadable}. A failed
 * read is never an empty answer, because absence is a claim the provider did not make. This adapter is the one place the
 * transport's own {@link ProviderUnreadable} is translated into the failure the port declares, so a consumer of
 * {@link OfferContentRead} catches one type and names no slice.
 *
 * <p><strong>What is not mapped.</strong> Element 04 names five further provider sections — {@code media}, {@code parameters},
 * {@code ratings}, {@code other_sellers}, {@code returns} — and the two bought counters, and no golden in element 09 states a
 * single value of any of them. Their wire shape would be invented here, so they stay absent on {@link OfferContent} until a golden
 * states them (element 09 RULE-5: the golden is the wire contract).
 */
@Component
final class ProviderOfferClient implements OfferContentRead {

    private static final String OFFERS = "/offers/";

    private static final String OFFER_NOT_FOUND = "OFFER_NOT_FOUND";

    private static final String NEW = "new";

    private static final String USED = "used";

    private static final String REFURBISHED = "refurbished";

    private static final String COMPANY = "company";

    private static final String PRIVATE = "private";

    /**
     * The amount {@link ProviderFault#priceChanged} answers for every offer it reads: {@code 101,89 zł} against the
     * {@code 85,67 zł} of the golden, which is the move checkout's {@code 422 PRICE_CHANGED} is decided on (checkout D46).
     *
     * <p><strong>One amount, every offer</strong> — this profile cannot express a per-offer move, and checkout's DoD42 observes one
     * ({@code OF-1001} up by {@code 2000}, everything else unchanged). A second offer therefore moves by whatever the gap between
     * its own amount and this one is, which the run that applies the profile must state: either the fault gains a per-offer target
     * or DoD42's difference is restated. Recorded by element 13 change 3, which moved the profile here from the retired checkout
     * fixture; this adapter owns the fault and its owner decides.
     */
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

    /** The transport's two reasons said in the shared failure's words — the port answers its own type, never a slice's. */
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

    /** One of element 04's three condition words; a word outside them is a body this read does not model. */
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

    /** RULE-2: no variant block is a single-variant offer, and the count it did not state stays absent. */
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

    /** RULE-3: a prior price is carried only when it is a reduction, because that is the only one a page prints. */
    private static Money priorOf(Money current, String prior) {
        if (current == null || prior == null) {
            return null;
        }
        Money stated = ProviderHttpClient.amountOf(prior);
        return stated.amount() > current.amount() ? stated : null;
    }

    /** RULE-1 and RULE-4: no state, no page and no hand-off decision, so an offer without one is a body this read does not model. */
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

    /**
     * One offer as element 09 states it, whole.
     *
     * @param identity     the offer's number, product number, title, brand, condition and breadcrumb
     * @param variants     the dimensions and the provider's selection; absent for a single-variant offer
     * @param price        the current amount, a prior one and a badge; absent when the offer is unpriced
     * @param availability the provider's own spelling of the offer's three states
     * @param stock        the warehouse's count, absent when it did not answer
     * @param seller       who sells it; absent when the provider names none
     * @param fulfilment   the warehouse and custom-order flag the estimate needs
     */
    private record Answer(Identity identity, Variants variants, Price price, ItemAvailability availability,
            Stock stock, Seller seller, Fulfilment fulfilment) {
    }

    /**
     * {@code product_number} travels as stated: the provider either states the catalogue's product identity or it is absent, and
     * the offer number is never put in its place (element 04 {@code identity.product_number}).
     */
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
