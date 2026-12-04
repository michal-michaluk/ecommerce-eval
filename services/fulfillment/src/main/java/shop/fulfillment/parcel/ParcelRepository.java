package shop.fulfillment.parcel;

import java.util.List;
import java.util.Optional;

import shop.fulfillment.kernel.LabelDocument;
import shop.fulfillment.kernel.ParcelId;

interface ParcelRepository {

    Optional<ParcelEditor> get(ParcelId parcelId);

    Optional<ParcelEditor> findByProcessing(String processingId);

    List<ParcelEditor> awaitingDelivery();

    ParcelId nextIdentity();

    void save(ParcelEditor parcel);

    Optional<LabelDocument> labelOf(ParcelId parcelId);

    void storeLabel(ParcelId parcelId, LabelDocument label);
}
