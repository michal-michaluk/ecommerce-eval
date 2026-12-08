package shop.shopping.offer;

import java.util.Objects;

public record Availability(Status status, Reason reason, boolean stale) {

    public enum Status {
        available,
        outOfStock,
        unavailable
    }

    public enum Reason {
        stillOnSale,
        removedFromOffer,
        noStock,
        notRead
    }

    public Availability {
        Objects.requireNonNull(status, "status");
        Objects.requireNonNull(reason, "reason");
    }

    public static Availability available() {
        return new Availability(Status.available, Reason.stillOnSale, false);
    }

    public static Availability availableWithoutStockRead() {
        return new Availability(Status.available, Reason.stillOnSale, true);
    }

    public static Availability outOfStock() {
        return new Availability(Status.outOfStock, Reason.noStock, false);
    }

    public static Availability removed() {
        return new Availability(Status.unavailable, Reason.removedFromOffer, false);
    }

    public static Availability unreadable() {
        return new Availability(Status.unavailable, Reason.notRead, true);
    }

    public boolean blocksHandover() {
        return status != Status.available;
    }
}
