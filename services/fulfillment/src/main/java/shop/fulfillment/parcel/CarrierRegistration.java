package shop.fulfillment.parcel;

import lombok.Builder;

import java.util.stream.Stream;

import shop.fulfillment.kernel.Address;
import shop.fulfillment.kernel.Delivery;
import shop.fulfillment.kernel.DeliveryLocation;
import shop.fulfillment.kernel.FulfillmentException;
import shop.fulfillment.kernel.ParcelReference;
import shop.fulfillment.kernel.RegistrationRequest;

@Builder
record CarrierRegistration(
        String senderStreet,
        String senderCity,
        String senderPostalCode,
        String senderCountry,
        int weightGrams) {

    static final int ONE_PARCEL = 1;

    RegistrationRequest requestFor(ParcelReference reference, Delivery delivery) {
        DeliveryLocation location = delivery.location();
        return RegistrationRequest.builder()
                .reference(reference)
                .sender(sender())
                .receiver(location.address())
                .pickupPointId(location.pointId())
                .weightGrams(weightGrams)
                .ofTotal(ONE_PARCEL)
                .serviceCode(delivery.methodCode())
                .build();
    }

    private Address sender() {
        if (Stream.of(senderStreet, senderCity, senderPostalCode, senderCountry).anyMatch(String::isBlank)) {
            throw new FulfillmentException(
                    FulfillmentException.Error.COMMAND_VALUE_MISSING, "fulfillment.carrier.sender");
        }
        return new Address(senderStreet, senderCity, senderPostalCode, senderCountry);
    }
}
