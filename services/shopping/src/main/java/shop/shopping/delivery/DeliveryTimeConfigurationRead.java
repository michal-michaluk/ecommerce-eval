package shop.shopping.delivery;

import java.util.Optional;

public interface DeliveryTimeConfigurationRead {

    Optional<DeliveryTimeConfiguration> read(String country);
}
