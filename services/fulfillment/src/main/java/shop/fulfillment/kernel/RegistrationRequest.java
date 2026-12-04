package shop.fulfillment.kernel;

import lombok.Builder;

@Builder
public record RegistrationRequest(
        ParcelReference reference,
        Address sender,
        Address receiver,
        String pickupPointId,
        int weightGrams,
        int ofTotal,
        String serviceCode,
        String cashOnDelivery,
        String declaredValue) {

    public RegistrationRequest {
        if (reference == null || sender == null) {
            throw new FulfillmentException(FulfillmentException.Error.COMMAND_VALUE_MISSING, "registrationRequest");
        }
        ensureDeliveryTargetExists(receiver, pickupPointId);
        if (weightGrams < 1) {
            throw new FulfillmentException(FulfillmentException.Error.WEIGHT_NOT_POSITIVE, weightGrams);
        }
        if (serviceCode == null || serviceCode.isBlank()) {
            throw new FulfillmentException(FulfillmentException.Error.COMMAND_VALUE_MISSING, "serviceCode");
        }
    }

    private static void ensureDeliveryTargetExists(Address receiver, String pickupPointId) {
        boolean byAddress = receiver != null && pickupPointId == null;
        boolean byPoint = receiver == null && pickupPointId != null;
        if (!byAddress && !byPoint) {
            throw new FulfillmentException(
                    FulfillmentException.Error.DELIVERY_LOCATION_AMBIGUOUS, pickupPointId, "registration");
        }
    }
}
