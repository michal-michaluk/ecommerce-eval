package shop.shopping.browsing;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

import shop.shopping.money.Money;
import shop.shopping.offer.ItemAvailability;

record ResultItem(
        String offerNumber,
        int position,
        String title,
        Boolean photo,
        Boolean otherOptions,
        Money price,
        ItemAvailability availability,
        Integer sellers,
        Integer variants) {

    enum Missing {

        photo,

        other_options,

        price
    }

    private static final String VARIANTS = "dostępne warianty";

    private static final String OFFERS = "zobacz %d %s";

    private static final String SEPARATOR = " · ";

    ResultItem {
        Objects.requireNonNull(offerNumber, "offerNumber");
        if (offerNumber.isBlank()) {
            throw new IllegalArgumentException("a row links to an offer, so its number is never blank");
        }
        if (position < 1) {
            throw new IllegalArgumentException("a row is placed on its page from 1, got " + position);
        }
        Objects.requireNonNull(title, "title");
        if (title.isBlank()) {
            throw new IllegalArgumentException("a row shows a concise title, so it is never blank");
        }
        if (sellers != null && sellers < 1) {
            throw new IllegalArgumentException("a product has at least one offer, got sellers " + sellers);
        }
        if (variants != null && variants < 1) {
            throw new IllegalArgumentException("a product carries at least one variant, got variants " + variants);
        }
    }

    List<Missing> missing() {
        List<Missing> missing = new ArrayList<>(Missing.values().length);
        if (!shown(photo)) {
            missing.add(Missing.photo);
        }
        if (!shown(otherOptions)) {
            missing.add(Missing.other_options);
        }
        if (price == null) {
            missing.add(Missing.price);
        }
        return List.copyOf(missing);
    }

    boolean complete() {
        return missing().isEmpty();
    }

    String affordance() {
        List<String> parts = Stream.of(variantsLabel(), offersLabel()).filter(Objects::nonNull).toList();
        return parts.isEmpty() ? null : String.join(SEPARATOR, parts);
    }

    private String variantsLabel() {
        return variants != null && variants > 1 ? VARIANTS : null;
    }

    private String offersLabel() {
        return sellers != null && sellers > 1 ? OFFERS.formatted(sellers, offersWord(sellers)) : null;
    }

    private static String offersWord(int sellers) {
        int last = sellers % 10;
        return last >= 2 && last <= 4 && sellers / 10 % 10 != 1 ? "oferty" : "ofert";
    }

    private static boolean shown(Boolean stated) {
        return stated != null && stated;
    }
}
