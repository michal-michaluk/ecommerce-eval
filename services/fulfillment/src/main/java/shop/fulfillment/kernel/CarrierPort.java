package shop.fulfillment.kernel;

import java.util.List;

public interface CarrierPort {

    Registration register(RegistrationRequest request);

    LabelDocument label(LabelRequest request);

    CollectionHandle requestCollection(CollectionRequest request);

    List<LegObservation> status(CarrierIdentity identity);
}
