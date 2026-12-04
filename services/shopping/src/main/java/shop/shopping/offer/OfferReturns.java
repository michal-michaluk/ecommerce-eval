package shop.shopping.offer;

import java.util.List;

public record OfferReturns(Integer days, Boolean free, List<String> programs) {

    public OfferReturns {
        if (days != null && days < 0) {
            throw new IllegalArgumentException("a return window cannot be negative, got " + days);
        }
        programs = programs == null ? List.of() : List.copyOf(programs);
    }
}
