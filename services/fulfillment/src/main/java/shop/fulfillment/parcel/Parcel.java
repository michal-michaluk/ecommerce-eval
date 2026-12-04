package shop.fulfillment.parcel;

import lombok.Builder;

import java.util.List;

import shop.fulfillment.kernel.CarrierIdentity;
import shop.fulfillment.kernel.CollectionHandle;
import shop.fulfillment.kernel.LegReached;
import shop.fulfillment.kernel.LegState;
import shop.fulfillment.kernel.OrderProcessingId;
import shop.fulfillment.kernel.ParcelId;
import shop.fulfillment.kernel.ParcelReference;
import shop.fulfillment.kernel.ParcelSequence;

@Builder
record Parcel(
        ParcelId parcelId,
        OrderProcessingId processingId,
        ParcelReference reference,
        CarrierIdentity carrierIdentity,
        ParcelSequence sequence,
        String serviceCode,
        int weightGrams,
        List<LegReached> legs,
        LegState legState,
        CollectionHandle collectionHandle,
        List<String> unmappedPayloads) {
}
