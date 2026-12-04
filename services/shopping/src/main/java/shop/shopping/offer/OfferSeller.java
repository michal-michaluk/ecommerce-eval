package shop.shopping.offer;

public record OfferSeller(String name, AccountType accountType, String recommends) {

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

    public boolean getsCompanyBadge() {
        return accountType == AccountType.company;
    }
}
