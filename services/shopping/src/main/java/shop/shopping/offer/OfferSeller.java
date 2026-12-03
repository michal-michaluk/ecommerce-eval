package shop.shopping.offer;

/**
 * Who sells the offer — element 04 {@code seller}, with the three facts RULE-5 attaches to them.
 *
 * <p>{@code name} is absent when the provider states none, and absence is a named state, not a defect: the page renders
 * <em>unstated</em> (RULE-5) and nothing here invents a name to fill it. A blank name is refused, because a blank label is not a
 * seller at all.
 *
 * <p>{@code recommends} is the provider's percent text carried exactly as stated ({@code 99,5} in the capture): absent means no
 * recommendation is shown (RULE-5), and no number is parsed here, because a percent this service recomputed would be a second
 * opinion about a figure the provider publishes.
 *
 * <p>{@code accountType} is what RULE-5's last clause decides on: a private seller is never given a company badge, which is
 * what {@link #getsCompanyBadge()} answers and what the type lets it answer.
 *
 * @param name        the seller's name as stated, absent when the provider names none
 * @param accountType whether the seller is a company or a private person, absent when the provider does not say
 * @param recommends  the recommendation percent as stated, absent when none is stated
 */
public record OfferSeller(String name, AccountType accountType, String recommends) {

    /**
     * The provider's two seller kinds. {@code privateSeller} carries the suffix because {@code private} is a Java keyword; the
     * adapter maps the wire's {@code "private"} onto it, and a private seller gets no company badge (element 04 RULE-5).
     */
    public enum AccountType {
        company,
        privateSeller
    }

    public OfferSeller {
        if (name != null && name.isBlank()) {
            throw new IllegalArgumentException("a seller name is stated or absent, never blank");
        }
        if (recommends != null && recommends.isBlank()) {
            throw new IllegalArgumentException("a recommendation is stated or absent, never blank");
        }
    }

    /**
     * Whether the seller may carry a company badge — RULE-5 states the badge for a company and never for a private seller, so a
     * private seller and an unstated account type both answer no.
     *
     * @return true only when the provider states a company
     */
    public boolean getsCompanyBadge() {
        return accountType == AccountType.company;
    }
}
