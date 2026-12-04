package shop.fulfillment.parcel;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import shop.fulfillment.kernel.DomainEvent;
import shop.fulfillment.kernel.LabelDocument;
import shop.fulfillment.kernel.LegState;
import shop.fulfillment.kernel.ParcelId;

class FakeParcelRepository implements ParcelRepository {

    final Map<String, ParcelEditor> parcels = new LinkedHashMap<>();
    final Map<String, LabelDocument> labels = new LinkedHashMap<>();
    final List<String> saved = new ArrayList<>();
    final List<DomainEvent> emitted = new ArrayList<>();
    private int minted;

    @Override
    public Optional<ParcelEditor> get(ParcelId parcelId) {
        return Optional.ofNullable(parcels.get(parcelId.value()));
    }

    @Override
    public Optional<ParcelEditor> findByProcessing(String processingId) {
        return parcels.values().stream()
                .filter(parcel -> processingId.equals(parcel.toSnapshot().processingId().value()))
                .findFirst();
    }

    @Override
    public List<ParcelEditor> awaitingDelivery() {
        return parcels.values().stream()
                .filter(parcel -> parcel.toSnapshot().legState() != LegState.DELIVERED_TO_CUSTOMER)
                .toList();
    }

    @Override
    public ParcelId nextIdentity() {
        return new ParcelId("PCL-2026-%04d".formatted(++minted));
    }

    @Override
    public void save(ParcelEditor parcel) {
        emitted.addAll(parcel.events);
        parcel.events.clear();
        parcels.put(parcel.parcelId.value(), parcel);
        saved.add(parcel.parcelId.value());
    }

    @Override
    public Optional<LabelDocument> labelOf(ParcelId parcelId) {
        return Optional.ofNullable(labels.get(parcelId.value()));
    }

    @Override
    public void storeLabel(ParcelId parcelId, LabelDocument label) {
        labels.put(parcelId.value(), label);
    }

    void store(ParcelEditor parcel) {
        parcels.put(parcel.parcelId.value(), parcel);
    }

    ParcelEditor stored(ParcelId parcelId) {
        return parcels.get(parcelId.value());
    }
}
